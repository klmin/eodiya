package com.klmin.eodiya

import com.klmin.eodiya.common.security.Identity
import com.klmin.eodiya.testing.EventExamples
import com.klmin.eodiya.testing.WalEvents
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

/** gateway 와 다른 서비스가 기대는 약속: 세션을 신원으로 바꾸고, 로그인이 끝나면 알린다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class IdentityTests {

    @LocalServerPort
    private var port: Int = 0

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    private lateinit var events: WalEvents

    private val email = "${UUID.randomUUID()}@example.com"

    @BeforeEach
    fun openWal() {
        events = WalEvents(jdbcClient, "identity_tests")
    }

    @AfterEach
    fun closeWal() = events.close()

    @Test
    fun turnsTheSessionIntoAnIdentityOtherServicesCanVerify() {
        val memberId = testMembers.signUp(email = email)
        val phone = login()
        val laptop = login()

        val identity = identityOf(phone)

        assertThat(identity.principal).isEqualTo(memberId)
        assertThat(identity.loginId).isEqualTo(identityOf(phone).loginId).isNotEqualTo(identityOf(laptop).loginId)
    }

    @Test
    fun checksCsrfForRequestsThatChangeSomething() {
        testMembers.signUp(email = email)
        val session = login()

        mockMvc.get("/internal/identity").andExpect { status { isUnauthorized() } }
        mockMvc.put("/internal/identity") { cookie(session) }.andExpect { status { isForbidden() } }
        mockMvc.put("/internal/identity") {
            cookie(session)
            with(csrf())
        }.andExpect { status { isOk() } }
    }

    @Test
    fun announcesEveryWayALoginEnds() {
        val memberId = testMembers.signUp(email = email)

        val loggedOut = login()
        val replaced = login()
        val loggedOutId = identityOf(loggedOut).loginId
        val replacedId = identityOf(replaced).loginId
        mockMvc.delete("/api/session") {
            cookie(loggedOut)
            with(csrf())
        }.andExpect { status { isNoContent() } }
        val current = login(replaced)
        val currentId = identityOf(current).loginId
        mockMvc.post("/api/me/withdrawal") {
            cookie(current)
            with(csrf())
            contentType = MediaType.APPLICATION_JSON
            content = """{"password":"${TestMembers.PASSWORD}"}"""
        }.andExpect { status { isNoContent() } }

        val expected = listOf(loggedOutId, replacedId, currentId).map { jsonMapper.readTree(EventExamples.loginEnded(memberId, listOf(it))) }
        assertThat(events.take("login-ended.v1")).containsExactlyElementsOf(expected)
    }

    private fun login(previous: Cookie? = null): Cookie = checkNotNull(
        mockMvc.post("/api/session") {
            previous?.let { cookie(it) }
            contentType = MediaType.APPLICATION_JSON
            content = """{"email":"$email","password":"${TestMembers.PASSWORD}"}"""
            with(csrf())
        }.andReturn().response.getCookie("EODIYA_SESSION"),
    )

    private fun identityOf(session: Cookie): Identity {
        val token = mockMvc.get("/internal/identity") { cookie(session) }.andExpect { status { isOk() } }.andReturn().response.contentAsString
        val decoder = NimbusJwtDecoder.withJwkSetUri("http://localhost:$port/internal/jwks").jwsAlgorithm(SignatureAlgorithm.ES256).build()
        return Identity.from(decoder.decode(token))
    }
}
