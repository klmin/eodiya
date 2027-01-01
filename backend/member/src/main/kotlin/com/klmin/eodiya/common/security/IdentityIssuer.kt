package com.klmin.eodiya.common.security

import com.nimbusds.jose.jwk.Curve
import com.nimbusds.jose.jwk.ECKey
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.ECKeyGenerator
import com.nimbusds.jose.jwk.source.ImmutableJWKSet
import com.nimbusds.jose.proc.SecurityContext
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.util.HexFormat
import java.util.UUID

/**
 * 세션을 확인한 회원을, 다른 서비스가 믿을 수 있는 짧은 신원으로 바꾼다. 요청 하나를 넘기는 데만 쓴다.
 * 키는 뜰 때 만든다. 다시 뜨면 서비스들이 새 공개키를 받아 간다. member 를 여러 대 띄우려면 키를 같이 써야 한다.
 */
@Component
class IdentityIssuer(private val clock: Clock) {

    private val key: ECKey = ECKeyGenerator(Curve.P_256).keyIDFromThumbprint(true).generate()
    private val encoder = NimbusJwtEncoder(ImmutableJWKSet<SecurityContext>(JWKSet(key)))

    val publicKeys: Map<String, Any> = JWKSet(key.toPublicJWK()).toJSONObject()

    fun issue(memberId: UUID, sessionId: String, operator: Boolean): String {
        val now = clock.instant()
        val claims = JwtClaimsSet.builder()
            .subject(memberId.toString())
            .claim(Identity.LOGIN_ID_CLAIM, loginIdOf(sessionId))
            .claim(Identity.OPERATOR_CLAIM, operator)
            .issuedAt(now)
            .expiresAt(now + LIFETIME)
            .build()
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.ES256).build(), claims)).tokenValue
    }

    private companion object {
        val LIFETIME: Duration = Duration.ofMinutes(1)
    }
}

/** 다른 서비스에 알려 줄 로그인의 이름. 세션 id 를 알면 그 사람이 될 수 있으므로 해시만 내보낸다. */
fun loginIdOf(sessionId: String): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(sessionId.toByteArray()))
