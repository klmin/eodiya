package com.klmin.eodiya

import com.klmin.eodiya.common.security.SsoClient
import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.crypto.RSASSAVerifier
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import jakarta.servlet.http.Cookie
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.json.JsonMapper
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import java.util.Date
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** auth-service 처럼 답하는 로그인 서버. 이 서비스가 낸 증명(private_key_jwt)과 PKCE 도 그쪽처럼 확인한다. */
class FakeSso : AutoCloseable {

    private val key = RSAKeyGenerator(2048).keyID("fake").generate()
    private val logins = ConcurrentHashMap<String, Login>()
    private val jsonMapper = JsonMapper()
    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0)

    /** 이 서비스의 공개키. 실제로는 로그인 서버가 주소로 받아 간다. */
    lateinit var clientKeys: JWKSet

    val issuer = "http://localhost:${server.address.port}/eodiya"

    init {
        val endpoints = mapOf(
            "issuer" to issuer,
            "authorization_endpoint" to "$issuer/authorize",
            "token_endpoint" to "$issuer/token",
            "jwks_uri" to "$issuer/jwks",
            "end_session_endpoint" to "$issuer/logout",
            "subject_types_supported" to listOf("public"),
        )
        server.createContext("/eodiya/.well-known/openid-configuration") { it.answer(200, endpoints) }
        server.createContext("/eodiya/jwks") { it.answer(200, JWKSet(key.toPublicJWK()).toJSONObject()) }
        server.createContext("/eodiya/token") { exchange ->
            val form = exchange.requestBody.readAllBytes().decodeToString().split("&").associate { pair -> pair.split("=").let { it[0] to URLDecoder.decode(it[1], Charsets.UTF_8) } }
            val login = logins.remove(form["code"])
            when {
                !provesClient(form.getValue("client_assertion")) -> exchange.answer(401, mapOf("error" to "invalid_client"))
                login == null || login.challenge != sha256(form.getValue("code_verifier")) -> exchange.answer(400, mapOf("error" to "invalid_grant"))
                else -> exchange.answer(200, mapOf("access_token" to "unused", "token_type" to "Bearer", "expires_in" to 900, "id_token" to idToken(login)))
            }
        }
        server.start()
    }

    /** 사용자가 로그인 화면에서 로그인을 마친 것. 돌아갈 주소의 code 를 준다. */
    fun approve(loginUrl: String, subject: String, nickname: String?, sid: String?, nonce: String? = null): String {
        val query = UriComponentsBuilder.fromUriString(loginUrl).build().queryParams.toSingleValueMap()
        return UUID.randomUUID().toString().also { logins[it] = Login(subject, nickname, sid, nonce ?: URLDecoder.decode(query.getValue("nonce"), Charsets.UTF_8), query.getValue("code_challenge")) }
    }

    fun logoutToken(subject: String, sid: String? = null, type: String = "logout+jwt", change: JWTClaimsSet.Builder.() -> Unit = {}): String = sign(
        type,
        claims(subject).claim("events", mapOf("http://schemas.openid.net/event/backchannel-logout" to emptyMap<String, Any>())).claim("sid", sid).apply(change),
    )

    private fun idToken(login: Login) = sign("JWT", claims(login.subject).claim("nonce", login.nonce).claim("nickname", login.nickname).claim("sid", login.sid))

    private fun claims(subject: String) = JWTClaimsSet.Builder().issuer(issuer).audience("eodiya").subject(subject).issueTime(Date()).expirationTime(Date.from(Instant.now().plusSeconds(120)))

    private fun sign(type: String, claims: JWTClaimsSet.Builder): String = SignedJWT(JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.keyID).type(JOSEObjectType(type)).build(), claims.build())
        .apply { sign(RSASSASigner(key)) }.serialize()

    private fun provesClient(assertion: String): Boolean {
        val jwt = SignedJWT.parse(assertion)
        val clientKey = clientKeys.getKeyByKeyId(jwt.header.keyID) as RSAKey? ?: return false
        return jwt.verify(RSASSAVerifier(clientKey)) && jwt.jwtClaimsSet.run { this.issuer == "eodiya" && subject == "eodiya" && audience == listOf(this@FakeSso.issuer) }
    }

    private fun sha256(verifier: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

    private fun HttpExchange.answer(status: Int, body: Any) = use {
        val bytes = jsonMapper.writeValueAsBytes(body)
        responseHeaders.add("Content-Type", "application/json")
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.write(bytes)
    }

    override fun close() = server.stop(0)

    private class Login(val subject: String, val nickname: String?, val sid: String?, val nonce: String, val challenge: String)
}

/** 로그인 버튼을 누르고 로그인 서버에 다녀오는 브라우저. */
class SsoBrowser(private val mockMvc: MockMvc, private val fakeSso: FakeSso, sso: SsoClient) {

    init {
        fakeSso.clientKeys = JWKSet.parse(sso.publicKeys)
    }

    fun login(subject: String, nickname: String? = "민", sid: String? = null, previous: Cookie? = null): Cookie {
        val (url, session) = start(previous)
        val answer = comeBack(url, fakeSso.approve(url, subject, nickname, sid), session)
        check(answer.redirectedUrl == "http://localhost:3000/login") { "login failed: ${answer.redirectedUrl}" }
        return checkNotNull(answer.getCookie(SESSION))
    }

    /** 로그인하러 갈 주소와, 로그인하는 동안 쓸 세션. */
    fun start(previous: Cookie? = null): Pair<String, Cookie> {
        val answer = mockMvc.post("/api/session") {
            previous?.let { cookie(it) }
            with(csrf())
        }.andExpect { status { isOk() } }.andReturn().response
        return JsonMapper().readTree(answer.contentAsString)["url"].asString() to (answer.getCookie(SESSION) ?: checkNotNull(previous))
    }

    fun comeBack(loginUrl: String, code: String, session: Cookie?): MockHttpServletResponse {
        val state = UriComponentsBuilder.fromUriString(loginUrl).build().queryParams.getFirst("state")!!
        return mockMvc.get(URI("/api/login/sso/callback?code=$code&state=$state")) { session?.let { cookie(it) } }
            .andExpect { status { is3xxRedirection() } }.andReturn().response
    }

    fun announceLogout(token: String): Int = mockMvc.post("/api/login/sso/logout") {
        contentType = MediaType.APPLICATION_FORM_URLENCODED
        param("logout_token", token)
    }.andReturn().response.status

    fun statusOfMe(session: Cookie): Int = mockMvc.get("/api/me") { cookie(session) }.andReturn().response.status

    private companion object {
        const val SESSION = "EODIYA_SESSION"
    }
}
