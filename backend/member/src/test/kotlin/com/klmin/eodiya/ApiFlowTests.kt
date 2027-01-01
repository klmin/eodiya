package com.klmin.eodiya

import com.klmin.eodiya.common.security.SsoClient
import com.klmin.eodiya.member.application.port.`in`.AgreeToTermsUseCase
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.application.port.`in`.SignInUseCase
import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.Terms
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.serializer.RedisSerializer
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.session.FindByIndexNameSessionRepository
import org.springframework.session.Session
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.springframework.web.util.UriComponentsBuilder
import org.testcontainers.junit.jupiter.Testcontainers
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.Date
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** 보안 필터, 컨트롤러, 서비스, DB, Redis 세션을 모두 이어서 권한과 흐름을 확인한다. 로그인 서버만 가짜다. */
// 세션 쿠키 설정(이름, HttpOnly, Secure)은 내장 톰캣에 적용되므로 실제 서버 환경으로 띄운다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class ApiFlowTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var signInUseCase: SignInUseCase

    @Autowired
    private lateinit var getMembersUseCase: GetMembersUseCase

    @Autowired
    private lateinit var agreeToTermsUseCase: AgreeToTermsUseCase

    @Autowired
    private lateinit var fakeSso: FakeSso

    @Autowired
    private lateinit var sso: SsoClient

    @Autowired
    private lateinit var redis: StringRedisTemplate

    @Autowired
    private lateinit var sessions: FindByIndexNameSessionRepository<out Session>

    private val browser by lazy { SsoBrowser(mockMvc, fakeSso, sso) }

    private val subject = "${UUID.randomUUID()}"

    @Test
    fun firstLoginCreatesTheMemberAndLaterLoginsFindIt() {
        val first = browser.login(subject, nickname = " 민 ")
        assertThat(first.isHttpOnly to first.secure).isEqualTo(true to true)
        assertThat(first.maxAge).isEqualTo(Duration.ofDays(7).toSeconds().toInt())
        mockMvc.get("/api/me") { cookie(first) }.andExpect {
            status { isOk() }
            jsonPath("$.nickname") { value("민") }
        }
        rename(first, "새 이름")

        // 로그인 서버의 닉네임은 처음에만 쓴다
        val second = browser.login(subject, nickname = "민")

        assertThat(me(second)).isEqualTo(me(first)).contains("새 이름")
    }

    @Test
    fun showsMyOwnRecord() {
        val session = browser.login(subject)
        val memberId = getMembersUseCase.findByAccount(Account(fakeSso.issuer, subject))!!.id
        agreeToTermsUseCase.agree(memberId, Terms.VERSION)

        mockMvc.get("/api/me/record") { cookie(session) }.andExpect {
            status { isOk() }
            jsonPath("$.account") { value(subject) }
            jsonPath("$.joinedAt") { isNotEmpty() }
            jsonPath("$.agreements.length()") { value(1) }
            jsonPath("$.agreements[0].version") { value(Terms.VERSION) }
        }
        mockMvc.get("/api/me/record").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun loggingOutEndsTheSessionAndPointsToTheLoginServer() {
        val session = browser.login(subject)

        val url = mockMvc.delete("/api/session") {
            cookie(session)
            with(csrf())
        }.andExpect { status { isOk() } }.andReturn().response.contentAsString.substringAfter("\"url\":\"").substringBefore('"')

        assertThat(browser.statusOfMe(session)).isEqualTo(401)
        assertThat(url).startsWith("${fakeSso.issuer}/logout?id_token_hint=ey").endsWith("&post_logout_redirect_uri=http%3A%2F%2Flocalhost%3A3000%2Flogin")
    }

    @Test
    fun finishesOnlyTheLoginThisBrowserStarted() {
        val (url, session) = browser.start()
        fun failed(code: String, at: Cookie?, from: String = url) = browser.comeBack(from, code, at).run {
            assertThat(redirectedUrl).isEqualTo("http://localhost:3000/login?error")
            assertThat(browser.statusOfMe(at ?: session)).isEqualTo(401)
        }
        // 남이 시작한 로그인의 주소를 눌러도 그 사람으로 로그인되지 않는다
        failed(fakeSso.approve(url, subject, "민", null), at = null)
        failed(fakeSso.approve(url, subject, "민", null), at = browser.start().second)
        failed("unknown-code", at = session)

        val (again, other) = browser.start()
        failed(fakeSso.approve(again, subject, "민", null, nonce = "someone-elses"), other, again)
        assertThat(getMembersUseCase.findByAccount(Account(fakeSso.issuer, subject))).isNull()
    }

    @Test
    fun asksTheLoginServerWithPkceAndNoSecret() {
        val query = UriComponentsBuilder.fromUriString(browser.start().first).build().queryParams.toSingleValueMap()

        assertThat(query).containsEntry("client_id", "eodiya").containsEntry("scope", "openid").containsEntry("code_challenge_method", "S256")
            .containsEntry("redirect_uri", "http://localhost:3000/api/login/sso/callback").containsKeys("state", "nonce")
        val keys = mockMvc.get("/api/login/sso/jwks").andExpect { status { isOk() } }.andReturn().response.contentAsString
        assertThat(keys).contains("\"kty\":\"RSA\"").doesNotContain("\"d\":", "\"p\":")
    }

    @Test
    fun endsOnlyTheLoginTheLoginServerAnnounced() {
        val (phone, laptop) = listOf("phone", "laptop").map { browser.login(subject, sid = it) }
        val stranger = browser.login("${UUID.randomUUID()}", sid = "phone")

        assertThat(browser.announceLogout(fakeSso.logoutToken(subject, sid = "phone"))).isEqualTo(200)
        assertThat(listOf(phone, laptop, stranger).map(browser::statusOfMe)).containsExactly(401, 200, 200)

        // sid 가 없으면 그 계정의 모든 로그인
        assertThat(browser.announceLogout(fakeSso.logoutToken(subject))).isEqualTo(200)
        assertThat(listOf(laptop, stranger).map(browser::statusOfMe)).containsExactly(401, 200)
        assertThat(browser.announceLogout(fakeSso.logoutToken("nobody"))).isEqualTo(200)
    }

    @Test
    fun ignoresLogoutTokensNotMeantForThisService() {
        val session = browser.login(subject, sid = "phone")
        val token = fakeSso.logoutToken(subject)
        val forged = token.substringBeforeLast('.') + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(256))

        val wrong = listOf(
            "garbage",
            forged,
            fakeSso.logoutToken(subject, type = "JWT"),
            fakeSso.logoutToken(subject) { audience("gateway-web") },
            fakeSso.logoutToken(subject) { issuer("https://evil.example") },
            fakeSso.logoutToken(subject) { claim("events", null) },
            fakeSso.logoutToken(subject) { claim("nonce", "n") },
            fakeSso.logoutToken(subject) { expirationTime(null) },
            fakeSso.logoutToken(subject) { expirationTime(Date.from(Instant.now().minusSeconds(600))) },
            fakeSso.logoutToken(subject) { subject(null) },
        )

        assertThat(wrong.map(browser::announceLogout)).containsOnly(400)
        assertThat(browser.statusOfMe(session)).isEqualTo(200)
    }

    // 쓰는 동안에도 끝나야 정지된 계정이 계속 남지 않는다
    @Test
    fun asksToLogInAgainAfterSevenDaysEvenWhileInUse() {
        val session = browser.login(subject)
        val id = Base64.getDecoder().decode(session.value).decodeToString()
        fun startedAgo(age: Duration) = redis.connectionFactory!!.connection.use {
            it.hashCommands().hSet("spring:session:sessions:$id".toByteArray(), "creationTime".toByteArray(), RedisSerializer.java().serialize(Instant.now().minus(age).toEpochMilli()))
        }

        startedAgo(Duration.ofDays(7).minusMinutes(5))
        assertThat(browser.statusOfMe(session)).isEqualTo(200)
        startedAgo(Duration.ofDays(7))
        assertThat(browser.statusOfMe(session)).isEqualTo(401)
        assertThat(sessions.findById(id)).isNull()
    }

    @Test
    fun changesNeedCsrfTokenAndReadsNeedLogin() {
        mockMvc.post("/api/session").andExpect { status { isForbidden() } }
        mockMvc.get("/api/me").andExpect {
            status { isUnauthorized() }
            header { exists("Set-Cookie") }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        }
    }

    @Test
    fun logsOutOnlyMyOtherDevices() {
        val (mine, second, third) = List(3) { browser.login(subject) }
        val strangers = browser.login("${UUID.randomUUID()}")

        mockMvc.delete("/api/me/other-sessions") {
            cookie(mine)
            with(csrf())
        }.andExpect { status { isNoContent() } }

        assertThat(listOf(mine, second, third, strangers).map(browser::statusOfMe)).containsExactly(200, 401, 401, 200)
    }

    @Test
    fun withdrawingLogsOutEverywhereAndComingBackMakesANewMember() {
        val devices = List(2) { browser.login(subject) }
        val before = me(devices.first())

        mockMvc.post("/api/me/withdrawal") {
            cookie(devices.first())
            with(csrf())
        }.andExpect { status { isNoContent() } }

        assertThat(devices.map(browser::statusOfMe)).containsOnly(401)
        assertThat(me(browser.login(subject))).isNotEqualTo(before)
    }

    @Test
    fun concurrentFirstLoginsMakeOneMember() {
        val account = Account(fakeSso.issuer, subject)

        val ids = Executors.newFixedThreadPool(4).use { pool -> pool.invokeAll(List(4) { Callable { signInUseCase.signIn(account, "민").id } }).map { it.get() } }

        assertThat(ids.distinct()).hasSize(1)
    }

    private fun me(session: Cookie): String = mockMvc.get("/api/me") { cookie(session) }.andExpect { status { isOk() } }.andReturn().response.contentAsString

    private fun rename(session: Cookie, nickname: String) = mockMvc.put("/api/me/nickname") {
        cookie(session)
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = """{"nickname":"$nickname"}"""
    }.andExpect { status { isOk() } }
}
