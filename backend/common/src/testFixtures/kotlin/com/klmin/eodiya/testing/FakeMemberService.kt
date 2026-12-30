package com.klmin.eodiya.testing

import com.nimbusds.jose.jwk.Curve
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.ECKeyGenerator
import com.nimbusds.jose.jwk.source.ImmutableJWKSet
import com.nimbusds.jose.proc.SecurityContext
import com.sun.net.httpserver.HttpServer
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import java.net.InetSocketAddress
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** 다른 서비스가 member 에 기대는 것: 신원의 공개키와 회원의 이름. */
class FakeMemberService {
    val nicknames = ConcurrentHashMap<UUID, String>()

    /** 이름을 물으면 실패한다. */
    @Volatile
    var down = false

    private val key = ECKeyGenerator(Curve.P_256).keyIDFromThumbprint(true).generate()
    private val encoder = NimbusJwtEncoder(ImmutableJWKSet<SecurityContext>(JWKSet(key)))
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/internal/jwks") { it.answer(200, JWKSet(key.toPublicJWK()).toString()) }
        createContext("/internal/members/") {
            val nickname = nicknames[UUID.fromString(it.requestURI.path.substringAfterLast('/'))]
            when {
                down -> it.answer(500)
                it.requestHeaders.getFirst("X-Internal-Key") != "local-only" -> it.answer(401)
                nickname == null -> it.answer(404)
                else -> it.answer(200, """{"nickname":"$nickname"}""")
            }
        }
        start()
    }

    val url = "http://127.0.0.1:${server.address.port}"

    fun stop() = server.stop(0)

    /** gateway 가 넣어 주는 신원. */
    fun token(memberId: UUID, loginId: String = "login"): String {
        val claims = JwtClaimsSet.builder().subject(memberId.toString()).claim("sid", loginId).expiresAt(Instant.now().plusSeconds(60)).build()
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.ES256).build(), claims)).tokenValue
    }
}
