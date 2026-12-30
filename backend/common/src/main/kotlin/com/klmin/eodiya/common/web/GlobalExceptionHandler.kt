package com.klmin.eodiya.common.web

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.error.ForbiddenException
import com.klmin.eodiya.common.error.NotFoundException
import com.klmin.eodiya.common.error.TooManyRequestsException
import com.klmin.eodiya.common.error.UnavailableException
import org.apache.tomcat.util.http.InvalidParameterException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.validation.method.ParameterErrors
import org.springframework.validation.method.ParameterValidationResult
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.method.annotation.HandlerMethodValidationException
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

// 오류 응답은 RFC 9457 Problem Details 형식으로 통일
@RestControllerAdvice
class GlobalExceptionHandler : ResponseEntityExceptionHandler() {

    @ExceptionHandler(DomainValidationException::class)
    fun handleDomainValidation(ex: DomainValidationException): ProblemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.message)

    @ExceptionHandler(NotFoundException::class)
    fun handleNotFound(ex: NotFoundException): ProblemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.message)

    @ExceptionHandler(ForbiddenException::class)
    fun handleForbidden(ex: ForbiddenException): ProblemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.message)

    @ExceptionHandler(ConflictException::class)
    fun handleConflict(ex: ConflictException): ProblemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.message)

    @ExceptionHandler(TooManyRequestsException::class)
    fun handleTooManyRequests(ex: TooManyRequestsException): ResponseEntity<ProblemDetail> {
        val seconds = ex.retryAfter.plusMillis(999).toSeconds()
        val wait = if (seconds < 60) "${seconds}초" else "${(seconds + 59) / 60}분"
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, seconds.toString())
            .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많습니다. $wait 뒤에 다시 시도해 주세요."))
    }

    @ExceptionHandler(UnavailableException::class)
    fun handleUnavailable(ex: UnavailableException): ProblemDetail {
        log.warn("unavailable: {}", ex.reason)
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.message)
    }

    // 퍼센트 인코딩이 깨진 쿼리 문자열(?cursor=%%%) 등은 Tomcat이 파라미터를 읽을 때 이 예외를 던진다.
    // Spring이 감싸지 않고 그대로 올라오므로 직접 받는다. 클라이언트 입력 오류라 ERROR 로그를 남기지 않고,
    // 메시지에 입력값이 들어 있어 응답에도 넣지 않는다
    @ExceptionHandler(InvalidParameterException::class)
    fun handleInvalidParameter(ex: InvalidParameterException): ProblemDetail {
        log.debug("invalid request parameter", ex)
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "요청 파라미터를 해석할 수 없습니다.")
    }

    // 처리하지 못한 예외도 Problem Details 로 응답한다. 내부 메시지는 응답에 넣지 않고 로그로만 남긴다
    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception): ProblemDetail {
        log.error("unhandled exception", ex)
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.")
    }

    // @Valid @RequestBody 검증 실패
    // 부모 메서드의 반환값이 @Nullable 이라 코틀린에서는 ResponseEntity<Any>? 로 받는다 (-Xjsr305=strict)
    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val errors = ex.bindingResult.fieldErrors.map { FieldError(it.field, it.defaultMessage) }
        return handleExceptionInternal(ex, invalidInput(ex.body, errors), headers, status, request)
    }

    // @RequestParam, @PathVariable 등에 붙인 제약(@Min, @Max ...) 검증 실패.
    // 같은 메서드에 이런 제약이 있으면 @RequestBody 검증 실패도 이쪽으로 온다
    override fun handleHandlerMethodValidationException(
        ex: HandlerMethodValidationException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val errors = ex.parameterValidationResults.flatMap { it.toFieldErrors() }
        return handleExceptionInternal(ex, invalidInput(ex.body, errors), headers, status, request)
    }

    private fun invalidInput(body: ProblemDetail, errors: List<FieldError>): ProblemDetail = body.apply {
        detail = INVALID_INPUT
        setProperty("errors", errors)
    }

    // 확장 함수: ParameterValidationResult 에 메서드를 추가한 것처럼 쓴다. 이 파일 안에서만 보인다(private)
    private fun ParameterValidationResult.toFieldErrors(): List<FieldError> = if (this is ParameterErrors) {
        fieldErrors.map { FieldError(it.field, it.defaultMessage) }
    } else {
        val name = methodParameter.parameterName
        resolvableErrors.map { FieldError(name, it.defaultMessage) }
    }

    data class FieldError(val field: String?, val message: String?)

    // 자바의 private static final 필드 자리. 클래스마다 하나만 있는 값은 companion object 에 둔다
    private companion object {
        private val log = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)
        private const val INVALID_INPUT = "입력값을 확인해 주세요."
    }
}
