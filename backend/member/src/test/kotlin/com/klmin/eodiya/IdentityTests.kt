package com.klmin.eodiya

import com.klmin.eodiya.common.security.Identity
import com.klmin.eodiya.common.security.InternalApiKey
import com.klmin.eodiya.common.security.SsoClient
import com.klmin.eodiya.member.application.port.`in`.ManageAccountUseCase
import com.klmin.eodiya.member.domain.Terms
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
import org.springframework.http.HttpMethod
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
import org.springframework.test.web.servlet.request
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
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
    private lateinit var manageAccountUseCase: ManageAccountUseCase

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    @Autowired
    private lateinit var fakeSso: FakeSso

    @Autowired
    private lateinit var sso: SsoClient

    private val browser by lazy { SsoBrowser(mockMvc, fakeSso, sso) }

    private lateinit var events: WalEvents

    private val subject = "${UUID.randomUUID()}"

    @BeforeEach
    fun openWal() {
        events = WalEvents(jdbcClient, "identity_tests")
    }

    @AfterEach
    fun closeWal() = events.close()

    @Test
    fun turnsTheSessionIntoAnIdentityOtherServicesCanVerify() {
        val memberId = testMembers.signUp(subject = subject)
        val phone = login()
        val laptop = login()

        val identity = identityOf(phone)

        assertThat(identity.principal).isEqualTo(memberId)
        assertThat(identity.loginId).isEqualTo(identityOf(phone).loginId).isNotEqualTo(identityOf(laptop).loginId)
    }

    @Test
    fun checksCsrfForRequestsThatChangeSomething() {
        testMembers.signUp(subject = subject)
        val session = login()

        mockMvc.get("/internal/identity").andExpect { status { isUnauthorized() } }
        mockMvc.put("/internal/identity") { cookie(session) }.andExpect { status { isForbidden() } }
        mockMvc.put("/internal/identity") {
            cookie(session)
            with(csrf())
        }.andExpect { status { isOk() } }
    }

    // 방, 대화, 위치는 모두 이 신원으로만 쓸 수 있어 여기서 막으면 다 막힌다
    @Test
    fun givesNoIdentityUntilTheMemberAgreesToTheTerms() {
        val session = login()
        fun expectAgreed(agreed: Boolean) {
            mockMvc.get("/api/me") { cookie(session) }.andExpect { jsonPath("$.agreedToTerms") { value(agreed) } }
            mockMvc.get("/internal/identity") { cookie(session) }.andExpect { status { isEqualTo(if (agreed) 200 else 403) } }
        }
        fun agree(version: String) = mockMvc.put("/api/me/terms-agreement") {
            cookie(session)
            with(csrf())
            contentType = MediaType.APPLICATION_JSON
            content = """{"version":"$version"}"""
        }.andReturn().response.status

        expectAgreed(false)
        assertThat(agree("2000-01-01")).isEqualTo(409)
        expectAgreed(false)
        assertThat(List(2) { agree(Terms.VERSION) }).containsOnly(204)
        expectAgreed(true)
    }

    @Test
    fun suspendsTheAccountEvenAfterItJoinsAgain() {
        val memberId = testMembers.signUp(subject = subject)
        val before = login()
        val loginId = identityOf(before).loginId
        fun suspension(method: HttpMethod, id: UUID = memberId) = mockMvc.request(method, "/internal/members/$id/suspension") { header(InternalApiKey.HEADER, "local-only") }.andReturn().response.status
        fun statusOf(session: Cookie, path: String) = mockMvc.get(path) { cookie(session) }.andReturn().response.status

        assertThat(List(2) { suspension(HttpMethod.PUT) }).containsOnly(204)
        assertThat(statusOf(before, "/api/me")).isEqualTo(401)
        assertThat(events.take("login-ended.v1")).containsExactly(jsonMapper.readTree(EventExamples.loginEnded(memberId, listOf(loginId))))

        // 다시 로그인하면 왜 막혔는지 보고 탈퇴할 수 있지만, 그 밖에는 아무것도 못 한다
        val again = login()
        mockMvc.get("/api/me") { cookie(again) }.andExpect { jsonPath("$.suspended") { value(true) } }
        assertThat(statusOf(again, "/internal/identity")).isEqualTo(403)
        mockMvc.put("/api/me/nickname") {
            cookie(again)
            with(csrf())
            contentType = MediaType.APPLICATION_JSON
            content = """{"nickname":"새 이름"}"""
        }.andExpect { status { isForbidden() } }
        mockMvc.post("/api/me/withdrawal") {
            cookie(again)
            with(csrf())
        }.andExpect { status { isNoContent() } }

        val rejoinedId = testMembers.signUp(subject = subject)
        val rejoined = login()
        assertThat(rejoinedId).isNotEqualTo(memberId)
        assertThat(statusOf(rejoined, "/internal/identity")).isEqualTo(403)
        assertThat(suspension(HttpMethod.DELETE, memberId)).isEqualTo(404)
        assertThat(suspension(HttpMethod.DELETE, rejoinedId)).isEqualTo(204)
        assertThat(statusOf(rejoined, "/internal/identity")).isEqualTo(200)
    }

    @Test
    fun letsOnlyOperatorsSuspendFromTheScreen() {
        val memberId = testMembers.signUp("막힐 사람", subject)
        val member = login()
        val operatorId = testMembers.signUp(subject = TestcontainersConfiguration.OPERATOR)
        val operator = browser.login(TestcontainersConfiguration.OPERATOR)
        fun call(session: Cookie, method: HttpMethod, id: UUID) = mockMvc.request(method, "/api/operator/suspended-members/$id") {
            cookie(session)
            with(csrf())
        }.andReturn().response.status
        fun listed() = mockMvc.get("/api/operator/suspended-members") { cookie(operator) }.andReturn().response.contentAsString

        assertThat(identityOf(operator).authorities.map { it.authority }).containsExactly("ROLE_OPERATOR")
        assertThat(identityOf(member).authorities).isEmpty()
        mockMvc.get("/api/me") { cookie(operator) }.andExpect { jsonPath("$.operator") { value(true) } }
        mockMvc.get("/api/me") { cookie(member) }.andExpect { jsonPath("$.operator") { value(false) } }

        mockMvc.get("/api/operator/suspended-members").andExpect { status { isUnauthorized() } }
        mockMvc.get("/api/operator/suspended-members") { cookie(member) }.andExpect { status { isForbidden() } }
        assertThat(call(member, HttpMethod.PUT, operatorId)).isEqualTo(403)
        assertThat(call(operator, HttpMethod.PUT, operatorId)).isEqualTo(400)

        assertThat(call(operator, HttpMethod.PUT, memberId)).isEqualTo(204)
        assertThat(listed()).contains("$memberId", "막힐 사람")
        mockMvc.get("/api/me") { cookie(member) }.andExpect { status { isUnauthorized() } }
        assertThat(call(operator, HttpMethod.DELETE, memberId)).isEqualTo(204)
        assertThat(listed()).doesNotContain("$memberId")
    }

    // 다른 테스트와 데이터베이스를 같이 쓰므로 늘어난 만큼만 본다
    @Test
    fun countsMembersByTheDayTheyJoinedInKorea() {
        testMembers.signUp(subject = TestcontainersConfiguration.OPERATOR)
        val operator = browser.login(TestcontainersConfiguration.OPERATOR)
        fun stats() = jsonMapper.readTree(mockMvc.get("/api/operator/member-stats") { cookie(operator) }.andExpect { status { isOk() } }.andReturn().response.contentAsByteArray)
        fun joined(stats: JsonNode) = stats["joined"].toList().map { it["count"].asInt() }
        val before = stats()

        val (_, yesterday, withdrawn) = List(3) { testMembers.signUp() }
        // 한국의 오늘 0시 1분 전
        jdbcClient.sql("update members set created_at = (date_trunc('day', now() at time zone 'Asia/Seoul') - interval '1 minute') at time zone 'Asia/Seoul' where id = ?").param(yesterday).update()
        manageAccountUseCase.withdraw(withdrawn)

        val after = stats()
        assertThat(after["members"].asInt() - before["members"].asInt()).isEqualTo(2)
        assertThat(joined(after)).hasSize(14)
        assertThat(joined(after).zip(joined(before), Int::minus).take(3)).containsExactly(2, 1, 0)
    }

    @Test
    fun announcesEveryWayALoginEnds() {
        val memberId = testMembers.signUp(subject = subject)

        val loggedOut = login()
        val replaced = login()
        val loggedOutId = identityOf(loggedOut).loginId
        val replacedId = identityOf(replaced).loginId
        mockMvc.delete("/api/session") {
            cookie(loggedOut)
            with(csrf())
        }.andExpect { status { isOk() } }
        val current = login(replaced)
        val currentId = identityOf(current).loginId
        mockMvc.post("/api/me/withdrawal") {
            cookie(current)
            with(csrf())
        }.andExpect { status { isNoContent() } }

        val expected = listOf(loggedOutId, replacedId, currentId).map { jsonMapper.readTree(EventExamples.loginEnded(memberId, listOf(it))) }
        assertThat(events.take("login-ended.v1")).containsExactlyElementsOf(expected)
    }

    private fun login(previous: Cookie? = null): Cookie = browser.login(subject, previous = previous)

    private fun identityOf(session: Cookie): Identity {
        val token = mockMvc.get("/internal/identity") { cookie(session) }.andExpect { status { isOk() } }.andReturn().response.contentAsString
        val decoder = NimbusJwtDecoder.withJwkSetUri("http://localhost:$port/internal/jwks").jwsAlgorithm(SignatureAlgorithm.ES256).build()
        return Identity.from(decoder.decode(token))
    }
}
