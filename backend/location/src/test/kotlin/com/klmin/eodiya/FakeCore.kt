package com.klmin.eodiya

import com.klmin.eodiya.common.security.Identity
import com.klmin.eodiya.common.security.InternalApiKey
import com.nimbusds.jose.jwk.Curve
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.ECKeyGenerator
import com.nimbusds.jose.jwk.source.ImmutableJWKSet
import com.nimbusds.jose.proc.SecurityContext
import com.sun.net.httpserver.HttpExchange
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
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** location 이 core 에 기대는 것: 신원의 공개키, 방에 있는 사람, 도착 메시지. */
class FakeCore {
    class Room {
        val participants = ConcurrentHashMap<UUID, Instant>()
        val messages = CopyOnWriteArrayList<String>()
    }

    val rooms = ConcurrentHashMap<UUID, Room>()

    /** 물을 때마다 답하기 전에 부른다. true 면 실패한다. */
    @Volatile
    var failing: () -> Boolean = { false }

    private val key = ECKeyGenerator(Curve.P_256).keyIDFromThumbprint(true).generate()
    private val encoder = NimbusJwtEncoder(ImmutableJWKSet<SecurityContext>(JWKSet(key)))
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newVirtualThreadPerTaskExecutor()
        createContext("/internal/jwks") { it.answer(200, JWKSet(key.toPublicJWK()).toString()) }
        createContext("/internal/rooms/", ::answerRoom)
        start()
    }

    val url = "http://127.0.0.1:${server.address.port}"

    fun stop() = server.stop(0)

    fun token(memberId: UUID, loginId: String): String {
        val claims = JwtClaimsSet.builder().subject(memberId.toString()).claim(Identity.LOGIN_ID_CLAIM, loginId).expiresAt(Instant.now().plusSeconds(60)).build()
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.ES256).build(), claims)).tokenValue
    }

    private fun answerRoom(exchange: HttpExchange) {
        val (roomId, what) = exchange.requestURI.path.removePrefix("/internal/rooms/").split("/")
        val room = rooms[UUID.fromString(roomId)] ?: Room()
        when {
            failing() -> exchange.answer(500, "")

            exchange.requestHeaders.getFirst(InternalApiKey.HEADER) != "local-only" -> exchange.answer(401, "")

            what == "presence" -> {
                val participants = room.participants.entries.sortedBy { it.value }.joinToString { (id, joinedAt) -> """{"memberId":"$id","joinedAt":"$joinedAt"}""" }
                exchange.answer(200, """{"participants":[$participants],"latestMessageSeq":${room.messages.size}}""")
            }

            else -> {
                room.messages += exchange.requestBody.readAllBytes().decodeToString()
                exchange.answer(204, null)
            }
        }
    }

    private fun HttpExchange.answer(status: Int, body: String?) {
        responseHeaders.add("Content-Type", "application/json")
        sendResponseHeaders(status, body?.toByteArray()?.size?.toLong() ?: -1)
        responseBody.use { stream -> body?.let { stream.write(it.toByteArray()) } }
    }
}
