package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.common.security.SsoLogin
import com.klmin.eodiya.common.security.SsoLoginResult
import com.klmin.eodiya.common.security.SsoProperties
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.application.port.`in`.SignInUseCase
import com.klmin.eodiya.member.domain.Account
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.core.Authentication
import org.springframework.security.core.AuthenticationException
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.stereotype.Component

/** 로그인 서버에서 돌아온 사람을 회원으로 로그인시키고, 어느 쪽이든 로그인 화면으로 보낸다. 원래 가려던 곳은 화면이 안다. */
@Component
class SsoLoginHandler(
    private val signInUseCase: SignInUseCase,
    private val getMembersUseCase: GetMembersUseCase,
    private val loginSession: LoginSession,
    private val properties: SsoProperties,
) : SsoLoginResult {

    override fun onAuthenticationSuccess(request: HttpServletRequest, response: HttpServletResponse, authentication: Authentication) {
        val idToken = (authentication.principal as OidcUser).idToken
        val member = signInUseCase.signIn(Account(idToken.issuer.toString(), idToken.subject!!), idToken.nickName)
        loginSession.open(member.id, SsoLogin(idToken.tokenValue, idToken.getClaimAsString("sid")), request, response)
        // 그사이 다른 기기에서 탈퇴했으면 closeAll 이 이 세션을 못 보고 지나갔을 수 있다
        if (getMembersUseCase.getMember(member.id).withdrawnAt != null) loginSession.close(request, response)
        response.sendRedirect(properties.loginPage)
    }

    override fun onAuthenticationFailure(request: HttpServletRequest, response: HttpServletResponse, exception: AuthenticationException) {
        log.warn("sso login failed: {}", (exception as? OAuth2AuthenticationException)?.error?.errorCode ?: exception.javaClass.simpleName)
        response.sendRedirect("${properties.loginPage}?error")
    }

    private companion object {
        private val log = LoggerFactory.getLogger(SsoLoginHandler::class.java)
    }
}
