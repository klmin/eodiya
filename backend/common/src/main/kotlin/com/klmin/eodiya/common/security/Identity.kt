package com.klmin.eodiya.common.security

import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.oauth2.jwt.Jwt
import java.util.UUID

/**
 * gateway 가 넘겨준, 지금 요청한 사람. 컨트롤러는 회원 id 만 필요하면 [CurrentMemberId], 어느 기기의 로그인인지도 필요하면 이것을 받는다.
 * loginId 는 로그인 하나를 가리키는 값이다. 이것으로 로그인할 수는 없다.
 */
class Identity(private val memberId: UUID, val loginId: String) : AbstractAuthenticationToken(emptyList()) {
    init {
        isAuthenticated = true
    }

    override fun getPrincipal(): UUID = memberId

    override fun getCredentials() = null

    companion object {
        const val LOGIN_ID_CLAIM = "sid"

        fun from(jwt: Jwt) = Identity(UUID.fromString(jwt.subject), checkNotNull(jwt.getClaimAsString(LOGIN_ID_CLAIM)))
    }
}
