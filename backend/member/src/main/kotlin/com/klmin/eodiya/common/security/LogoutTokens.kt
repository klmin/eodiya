package com.klmin.eodiya.common.security

import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.jwk.source.JWKSourceBuilder
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier
import com.nimbusds.jose.proc.SecurityContext
import com.nimbusds.jose.util.DefaultResourceRetriever
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.oauth2.jwt.JwtIssuerValidator
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.stereotype.Component
import org.springframework.util.function.SingletonSupplier
import java.net.URI
import java.time.Clock

/** 로그인 서버가 "이 로그인이 끝났다"고 보내는 서명된 알림을 확인한다 (OIDC Back-Channel Logout). */
@Component
class LogoutTokens(private val client: SsoClient, private val properties: SsoProperties, private val clock: Clock) {

    private val decoder = SingletonSupplier.of { create() }

    /** 로그인 서버가 이 서비스에 보낸 것이 아니면 null. */
    fun read(token: String): LogoutToken? = try {
        val jwt = decoder.obtain().decode(token)
        LogoutToken(jwt.issuer.toString(), jwt.subject!!, jwt.getClaimAsString("sid"))
    } catch (_: JwtException) {
        null
    }

    private fun create(): NimbusJwtDecoder {
        val keys = JWKSourceBuilder.create<SecurityContext>(URI(client.registration.providerDetails.jwkSetUri!!).toURL(), DefaultResourceRetriever(TIMEOUT_MILLIS, TIMEOUT_MILLIS)).build()
        return NimbusJwtDecoder.withJwkSource(keys)
            // 같은 키로 서명한 ID 토큰을 대신 보내지 못하게 종류를 본다
            .jwtProcessorCustomizer { it.jwsTypeVerifier = DefaultJOSEObjectTypeVerifier(JOSEObjectType("logout+jwt")) }
            .build().apply {
                setJwtValidator(
                    DelegatingOAuth2TokenValidator<Jwt>(
                        JwtTimestampValidator().apply { setClock(clock) },
                        JwtIssuerValidator(properties.issuer),
                        { if (isLogoutOfThisService(it)) OAuth2TokenValidatorResult.success() else OAuth2TokenValidatorResult.failure(OAuth2Error("invalid_request")) },
                    ),
                )
            }
    }

    // 누구의 로그인인지 있어야 하고, 로그인할 때만 쓰는 nonce 는 있으면 안 된다
    private fun isLogoutOfThisService(token: Jwt): Boolean = token.expiresAt != null &&
        !token.subject.isNullOrBlank() &&
        token.audience.orEmpty().contains(properties.clientId) &&
        token.getClaimAsMap("events").orEmpty().containsKey(EVENT) &&
        !token.hasClaim("nonce")

    private companion object {
        const val EVENT = "http://schemas.openid.net/event/backchannel-logout"

        // 로그인 서버는 답을 오래 기다리지 않는다
        const val TIMEOUT_MILLIS = 2_000
    }
}

/** sid 가 없으면 그 계정의 모든 로그인이 끝났다. */
data class LogoutToken(val issuer: String, val subject: String, val sid: String?)
