package com.klmin.eodiya.common.security

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.logout.LogoutHandler
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.session.FindByIndexNameSessionRepository
import org.springframework.stereotype.Component
import java.util.UUID

/** 비밀번호 확인이 끝난 회원의 로그인 세션을 열고 닫는다. 세션에는 회원 id 만 둔다. */
@Component
class LoginSession(
    private val securityContextRepository: SecurityContextRepository,
    private val sessionAuthenticationStrategy: SessionAuthenticationStrategy,
    private val logoutHandler: LogoutHandler,
    private val sessionRepository: FindByIndexNameSessionRepository<*>,
    private val loginEvents: LoginEvents,
) {

    fun open(memberId: UUID, request: HttpServletRequest, response: HttpServletResponse) {
        // 앞서 로그인한 사람의 세션과 거기 딸린 것(푸시 구독)이 이어지지 않게 새 세션으로 시작한다
        announceEnding(request)
        request.getSession(false)?.invalidate()
        val authentication = UsernamePasswordAuthenticationToken.authenticated(memberId, null, emptyList())
        // 세션 고정 공격을 막기 위해 세션 id 를 바꾸고 CSRF 토큰도 새로 만든다
        sessionAuthenticationStrategy.onAuthentication(authentication, request, response)
        val context = SecurityContextHolder.createEmptyContext().apply { this.authentication = authentication }
        SecurityContextHolder.setContext(context)
        securityContextRepository.saveContext(context, request, response)
    }

    /** 이 회원이 로그인한 모든 기기를 로그아웃시킨다. 열려 있는 WebSocket 은 다음 점검 때 닫힌다. */
    fun closeAll(memberId: UUID) = close(memberId, idsOf(memberId))

    /** keep 만 남기고 로그아웃시킨다. */
    fun closeOthers(memberId: UUID, keep: String) = close(memberId, idsOf(memberId) - keep)

    private fun idsOf(memberId: UUID): Set<String> = sessionRepository.findByPrincipalName(memberId.toString()).keys

    private fun close(memberId: UUID, sessionIds: Set<String>) {
        loginEvents.ending(memberId, sessionIds)
        sessionIds.forEach(sessionRepository::deleteById)
    }

    fun close(request: HttpServletRequest, response: HttpServletResponse) {
        announceEnding(request)
        logoutHandler.logout(request, response, SecurityContextHolder.getContext().authentication)
    }

    private fun announceEnding(request: HttpServletRequest) {
        val memberId = SecurityContextHolder.getContext().authentication?.principal as? UUID ?: return
        request.getSession(false)?.let { loginEvents.ending(memberId, listOf(it.id)) }
    }
}
