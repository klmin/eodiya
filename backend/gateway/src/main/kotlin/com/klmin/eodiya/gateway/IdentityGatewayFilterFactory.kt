package com.klmin.eodiya.gateway

import org.springframework.beans.factory.annotation.Value
import org.springframework.cloud.gateway.filter.GatewayFilter
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseEntity
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.http.server.reactive.ServerHttpRequest
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.toEntity
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import reactor.netty.http.client.HttpClient

/**
 * 세션을 모르는 서비스로 가는 요청에 붙이는 필터(`Identity`).
 * member 에 세션을 확인받아 짧게 유효한 서명된 신원으로 바꿔 넘긴다. 세션 쿠키는 member 밖의 서비스로 보내지 않는다 (ADR 0012).
 */
@Component
class IdentityGatewayFilterFactory(httpClient: HttpClient, @Value("\${eodiya.member-url}") memberUrl: String) : AbstractGatewayFilterFactory<IdentityGatewayFilterFactory.Config>(Config::class.java) {

    private val member = WebClient.builder().baseUrl(memberUrl).clientConnector(ReactorClientHttpConnector(httpClient)).build()

    override fun apply(config: Config) = GatewayFilter { exchange, chain ->
        identify(exchange.request).flatMap { identity ->
            identity.headers[HttpHeaders.SET_COOKIE]?.let { exchange.response.headers.addAll(HttpHeaders.SET_COOKIE, it) }
            if (identity.statusCode.is2xxSuccessful) {
                chain.filter(exchange.mutate().request(exchange.request.carrying(identity.body!!)).build())
            } else {
                exchange.answer(identity)
            }
        }
    }

    // 원래 요청과 같은 메서드로 물어, 바꾸는 요청이면 CSRF 토큰도 member 가 확인하게 한다. HEAD 는 답에 본문(신원)이 없어 GET 으로 묻는다
    private fun identify(request: ServerHttpRequest): Mono<ResponseEntity<String>> = member.method(request.method.takeUnless { it == HttpMethod.HEAD } ?: HttpMethod.GET)
        .uri("/internal/identity")
        .headers { headers -> CREDENTIALS.forEach { name -> request.headers[name]?.let { headers.addAll(name, it) } } }
        .exchangeToMono { it.toEntity<String>() }

    private fun ServerHttpRequest.carrying(identity: String) = mutate().headers {
        it.remove(HttpHeaders.COOKIE)
        it.setBearerAuth(identity)
    }.build()

    /** 로그인이 필요하다거나 CSRF 토큰이 틀렸다는 member 의 답을 그대로 준다. */
    private fun ServerWebExchange.answer(identity: ResponseEntity<String>): Mono<Void> {
        response.statusCode = identity.statusCode
        response.headers.contentType = identity.headers.contentType
        return response.writeWith(Mono.justOrEmpty(identity.body).map { response.bufferFactory().wrap(it.toByteArray()) })
    }

    /** 정할 것이 없다. */
    class Config

    private companion object {
        val CREDENTIALS = listOf(HttpHeaders.COOKIE, "X-XSRF-TOKEN")
    }
}
