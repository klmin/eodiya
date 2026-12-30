package com.klmin.eodiya.gateway

import org.slf4j.LoggerFactory
import org.springframework.boot.webflux.error.ErrorWebExceptionHandler
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.stereotype.Component
import org.springframework.web.ErrorResponse
import org.springframework.web.reactive.function.client.WebClientRequestException
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import tools.jackson.databind.json.JsonMapper
import java.io.IOException

/** 뒤의 서비스에 닿지 못했을 때도 다른 API 오류와 같은 형식(Problem Details)으로 답한다. */
@Component
@Order(-2) // Spring Boot 의 기본 오류 처리(-1)보다 먼저
class GatewayErrorHandler(private val jsonMapper: JsonMapper) : ErrorWebExceptionHandler {

    override fun handle(exchange: ServerWebExchange, ex: Throwable): Mono<Void> {
        val response = exchange.response
        if (response.isCommitted) return Mono.error(ex)
        val status = statusOf(ex)
        if (status.is5xxServerError) log.error("{} {}: {}", status.value(), exchange.request.method, ex.javaClass.simpleName)
        response.statusCode = status
        response.headers.contentType = MediaType.APPLICATION_PROBLEM_JSON
        val problem = ProblemDetail.forStatusAndDetail(status, if (status.is5xxServerError) "잠시 후 다시 시도해 주세요." else "요청을 처리할 수 없습니다.")
        return response.writeWith(Mono.fromSupplier { response.bufferFactory().wrap(jsonMapper.writeValueAsBytes(problem)) })
    }

    private fun statusOf(ex: Throwable): HttpStatusCode = when (ex) {
        is ErrorResponse -> ex.statusCode

        // 연결 거절, 이름을 찾지 못함, 응답 도중 끊김. 신원을 물을 때는 WebClient 가 한 번 감싼다
        is IOException, is WebClientRequestException -> HttpStatus.SERVICE_UNAVAILABLE

        else -> HttpStatus.INTERNAL_SERVER_ERROR
    }

    private companion object {
        private val log = LoggerFactory.getLogger(GatewayErrorHandler::class.java)
    }
}
