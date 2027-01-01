package com.klmin.eodiya.common.security

import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.jwt.Jwt
import java.util.UUID

/**
 * gateway 가 넘겨준, 지금 요청한 사람. 컨트롤러는 회원 id 만 필요하면 [CurrentMemberId], 어느 기기의 로그인인지도 필요하면 이것을 받는다.
 * 운영자이면 `/api/operator` 를 부를 수 있다 (ADR 0047).
 * loginId 는 로그인 하나를 가리키는 값이다. 이것으로 로그인할 수는 없다.
 */
class Identity(private val memberId: UUID, val loginId: String, operator: Boolean = false) : AbstractAuthenticationToken(if (operator) listOf(SimpleGrantedAuthority("ROLE_$OPERATOR")) else emptyList()) {
    init {
        isAuthenticated = true
    }

    override fun getPrincipal(): UUID = memberId

    override fun getCredentials() = null

    companion object {
        const val LOGIN_ID_CLAIM = "sid"
        const val OPERATOR_CLAIM = "operator"
        const val OPERATOR = "OPERATOR"

        fun from(jwt: Jwt) = Identity(UUID.fromString(jwt.subject), checkNotNull(jwt.getClaimAsString(LOGIN_ID_CLAIM)), jwt.getClaimAsBoolean(OPERATOR_CLAIM) == true)
    }
}
