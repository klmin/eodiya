package com.klmin.eodiya.common.security

import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/** 컨트롤러에 닿기 전에 막힌 요청도 다른 오류와 같은 형식(Problem Details)으로 답한다. */
@Component
class SecurityProblems(private val jsonMapper: JsonMapper) {

    val unauthorized = AuthenticationEntryPoint { _, response, _ -> response.write(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.") }

    val forbidden = AccessDeniedHandler { _, response, _ -> response.write(HttpStatus.FORBIDDEN, "요청을 처리할 권한이 없습니다.") }

    private fun HttpServletResponse.write(status: HttpStatus, detail: String) {
        this.status = status.value()
        contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        characterEncoding = Charsets.UTF_8.name()
        jsonMapper.writeValue(outputStream, ProblemDetail.forStatusAndDetail(status, detail))
    }
}
