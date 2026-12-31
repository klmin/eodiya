package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.common.security.LogoutTokens
import com.klmin.eodiya.common.security.SsoClient
import com.klmin.eodiya.common.security.SsoProperties
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.domain.Account
import io.swagger.v3.oas.annotations.Hidden
import org.slf4j.LoggerFactory
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/** 로그인 서버가 부른다. */
@Hidden
@RestController
class SsoController(
    private val sso: SsoClient,
    private val logoutTokens: LogoutTokens,
    private val getMembersUseCase: GetMembersUseCase,
    private val loginSession: LoginSession,
) {

    /** 이 서비스가 보낸 것인지 확인할 공개키. */
    @GetMapping(SsoProperties.JWKS_PATH)
    fun publicKeys(): Map<String, Any> = sso.publicKeys

    /** 다른 서비스에서 로그아웃했을 때 여기서도 로그아웃시킨다. */
    @PostMapping(SsoProperties.LOGOUT_PATH, consumes = [MediaType.APPLICATION_FORM_URLENCODED_VALUE])
    fun loggedOut(@RequestParam("logout_token") token: String): ResponseEntity<Void> {
        val logout = logoutTokens.read(token) ?: return ResponseEntity.badRequest().build<Void>().also { log.warn("invalid logout token") }
        getMembersUseCase.findByAccount(Account(logout.issuer, logout.subject))?.let { member ->
            logout.sid?.let { loginSession.closeSso(member.id, it) } ?: loginSession.closeAll(member.id)
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).build()
    }

    private companion object {
        private val log = LoggerFactory.getLogger(SsoController::class.java)
    }
}
