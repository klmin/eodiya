package com.klmin.eodiya.common.security

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.logout.LogoutHandler
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.session.FindByIndexNameSessionRepository
import org.springframework.session.Session
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.util.UUID

/** 로그인 서버가 확인한 회원의 로그인 세션을 열고 닫는다. 세션에는 회원 id 와, 로그인 서버에서 로그아웃할 때 쓸 것만 둔다. */
@Component
class LoginSession(
    private val securityContextRepository: SecurityContextRepository,
    private val sessionAuthenticationStrategy: SessionAuthenticationStrategy,
    private val logoutHandler: LogoutHandler,
    private val sessionRepository: FindByIndexNameSessionRepository<*>,
    private val loginEvents: LoginEvents,
    private val clock: Clock,
) {

    fun open(memberId: UUID, sso: SsoLogin, request: HttpServletRequest, response: HttpServletResponse) {
        // 앞서 로그인한 사람의 세션과 거기 딸린 것(푸시 구독)이 이어지지 않게 새 세션으로 시작한다
        announceEnding(request)
        request.getSession(false)?.invalidate()
        val session = request.getSession(true)
        session.maxInactiveInterval = LIFETIME.toSeconds().toInt()
        session.setAttribute(SSO_ID_TOKEN, sso.idToken)
        session.setAttribute(SSO_SESSION_ID, sso.sessionId)
        val authentication = UsernamePasswordAuthenticationToken.authenticated(memberId, null, emptyList())
        // 세션 고정 공격을 막기 위해 세션 id 를 바꾸고 CSRF 토큰도 새로 만든다
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response)
        val context = SecurityContextHolder.createEmptyContext().apply { this.authentication = authentication }
        SecurityContextHolder.setContext(context)
        securityContextRepository.saveContext(context, request, response)
    }

    /** 이 회원이 로그인한 모든 기기를 로그아웃시킨다. 열려 있는 WebSocket 은 다음 점검 때 닫힌다. */
    fun closeAll(memberId: UUID) = close(memberId, sessionsOf(memberId).keys)

    /** keep 만 남기고 로그아웃시킨다. */
    fun closeOthers(memberId: UUID, keep: String) = close(memberId, sessionsOf(memberId).keys - keep)

    /** 로그인 서버의 로그인 하나에서 나온 것만 로그아웃시킨다. */
    fun closeSso(memberId: UUID, ssoSessionId: String) = close(memberId, sessionsOf(memberId).filterValues { it.getAttribute<String>(SSO_SESSION_ID) == ssoSessionId }.keys)

    private fun sessionsOf(memberId: UUID): Map<String, Session> = sessionRepository.findByPrincipalName(memberId.toString())

    private fun close(memberId: UUID, sessionIds: Set<String>) {
        loginEvents.ending(memberId, sessionIds)
        sessionIds.forEach(sessionRepository::deleteById)
    }

    /** 닫은 로그인의 ID 토큰을 준다. 로그인 서버에서도 로그아웃할 때 낸다. */
    fun close(request: HttpServletRequest, response: HttpServletResponse): String? {
        val idToken = request.getSession(false)?.getAttribute(SSO_ID_TOKEN) as String?
        announceEnding(request)
        logoutHandler.logout(request, response, SecurityContextHolder.getContext().authentication)
        return idToken
    }

    /** 로그인 서버는 계정이 정지된 것을 알려 주지 않는다. 계속 쓰고 있어도 LIFETIME 마다 다시 로그인해 확인받게 한다. */
    fun closeIfTooOld(request: HttpServletRequest, response: HttpServletResponse) {
        val session = request.getSession(false) ?: return
        if (clock.millis() - session.creationTime >= LIFETIME.toMillis()) close(request, response)
    }

    // 로그인하는 중에는 SecurityContextHolder 에 이미 새로 로그인한 사람이 있다. 세션에 있던 사람을 본다
    private fun announceEnding(request: HttpServletRequest) {
        val memberId = securityContextRepository.loadDeferredContext(request).get().authentication?.principal as? UUID ?: return
        request.getSession(false)?.let { loginEvents.ending(memberId, listOf(it.id)) }
    }

    companion object {
        /** 쿠키의 수명(server.servlet.session.cookie.max-age)과 같다. */
        val LIFETIME: Duration = Duration.ofDays(7)
        private const val SSO_ID_TOKEN = "sso.idToken"
        private const val SSO_SESSION_ID = "sso.sessionId"
    }
}

/** 로그인 서버에서 온 로그인. sessionId(sid)는 그 서버가 로그아웃을 알릴 때 쓴다. */
class SsoLogin(val idToken: String, val sessionId: String?)
