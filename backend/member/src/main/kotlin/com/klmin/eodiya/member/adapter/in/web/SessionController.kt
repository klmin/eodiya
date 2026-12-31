package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.common.security.SsoClient
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** 로그인과 로그아웃. 둘 다 로그인 서버에 다녀와야 끝나므로 화면이 옮겨 갈 주소를 준다. */
@RestController
@RequestMapping("/api/session")
class SessionController(private val sso: SsoClient, private val loginSession: LoginSession) {

    // 회사나 통신사처럼 여럿이 한 주소를 쓰는 경우를 생각해 넉넉하게 둔다
    @RateLimited("login", limit = 60, periodSeconds = 600, by = RateLimited.Caller.ADDRESS)
    @PostMapping
    fun login(request: HttpServletRequest, response: HttpServletResponse) = NextPageResponse(sso.startLogin(request, response))

    /** 여기서는 바로 로그아웃된다. 받은 주소로 가면 로그인 서버와 그 서버를 쓰는 다른 서비스에서도 로그아웃된다. */
    @DeleteMapping
    fun logout(request: HttpServletRequest, response: HttpServletResponse) = NextPageResponse(sso.logoutUrl(loginSession.close(request, response)))
}

data class NextPageResponse(@field:Schema(requiredMode = Schema.RequiredMode.REQUIRED) val url: String)
