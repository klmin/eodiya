package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.SignUpCommand
import com.klmin.eodiya.member.application.port.`in`.SignUpUseCase
import jakarta.servlet.http.Cookie
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** 보안 필터, 컨트롤러, 서비스, DB, Redis 세션을 모두 이어서 권한과 흐름을 확인한다. */
// 세션 쿠키 설정(이름, HttpOnly, Secure)은 내장 톰캣에 적용되므로 실제 서버 환경으로 띄운다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class ApiFlowTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var signUpUseCase: SignUpUseCase

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var testMailbox: TestMailbox

    @Test
    fun signUpLoginMeLogout() {
        val email = "${UUID.randomUUID()}@example.com"
        val credentials = """{"email":"$email","password":"$PASSWORD"}"""
        fun signUp(code: String) = mockMvc.post("/api/members") { json("""{"email":"$email","password":"$PASSWORD","nickname":"민","code":"$code"}""") }
        requestCode(email, "SIGN_UP")
        val code = testMailbox.codeTo(email)
        signUp(if (code == "00000000") "00000001" else "00000000").andExpect { status { isBadRequest() } }
        signUp(code).andExpect { status { isCreated() } }
        signUp(code).andExpect { status { isBadRequest() } }
        mockMvc.post("/api/session") { json("""{"email":"$email","password":"wrong-password"}""") }.andExpect {
            status { isUnauthorized() }
            header { string("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE) }
        }

        val login = mockMvc.post("/api/session") { json(credentials) }.andExpect { status { isOk() } }.andReturn().response
        val cookie = checkNotNull(login.getCookie("EODIYA_SESSION"))
        assertThat(cookie.isHttpOnly).isTrue()
        assertThat(cookie.secure).isTrue()

        mockMvc.get("/api/me") { cookie(cookie) }.andExpect {
            status { isOk() }
            jsonPath("$.email") { value(email) }
        }
        mockMvc.delete("/api/session") {
            cookie(cookie)
            with(csrf())
        }.andExpect { status { isNoContent() } }
        mockMvc.get("/api/me") { cookie(cookie) }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun resettingPasswordLogsOutEveryDevice() {
        val email = "${UUID.randomUUID()}@example.com"
        testMembers.signUp(email = email)
        fun login(password: String) = mockMvc.post("/api/session") { json("""{"email":"$email","password":"$password"}""") }.andReturn().response
        val devices = List(2) { checkNotNull(login(PASSWORD).getCookie("EODIYA_SESSION")) }
        val other = checkNotNull(
            "${UUID.randomUUID()}@example.com".let { mail ->
                testMembers.signUp(email = mail)
                mockMvc.post("/api/session") { json("""{"email":"$mail","password":"$PASSWORD"}""") }.andReturn().response.getCookie("EODIYA_SESSION")
            },
        )
        requestCode(email, "RESET_PASSWORD")
        val reset = """{"email":"$email","code":"${testMailbox.codeTo(email)}","newPassword":"new-correct-horse"}"""

        mockMvc.post("/api/password-resets") { json(reset) }.andExpect { status { isNoContent() } }

        devices.forEach { device -> mockMvc.get("/api/me") { cookie(device) }.andExpect { status { isUnauthorized() } } }
        mockMvc.get("/api/me") { cookie(other) }.andExpect { status { isOk() } }
        assertThat(login(PASSWORD).status).isEqualTo(401)
        assertThat(login("new-correct-horse").status).isEqualTo(200)
        mockMvc.post("/api/password-resets") { json(reset) }.andExpect { status { isBadRequest() } }
    }

    // 응답은 같고, 메일 주인만 알 수 있다
    @Test
    fun codeRequestNeverRevealsWhetherTheEmailIsUsed() {
        val joined = "${UUID.randomUUID()}@example.com"
        val unknown = "${UUID.randomUUID()}@example.com"
        testMembers.signUp(email = joined)

        requestCode(joined, "SIGN_UP")
        assertThat(testMailbox.lastTo(joined).subject).contains("이미 가입한")
        requestCode(unknown, "RESET_PASSWORD")
        assertThat(testMailbox.lastTo(unknown).subject).contains("가입하지 않은")
        listOf(joined, unknown).forEach { assertThat(testMailbox.lastTo(it).text).doesNotContainPattern("[0-9]{8}") }
    }

    @Test
    fun changesNeedCsrfTokenAndReadsNeedLogin() {
        mockMvc.post("/api/session") {
            contentType = MediaType.APPLICATION_JSON
            content = "{}"
        }.andExpect { status { isForbidden() } }
        mockMvc.get("/api/me").andExpect {
            status { isUnauthorized() }
            header { exists("Set-Cookie") }
        }
    }

    @Test
    fun changingPasswordKeepsOnlyThisDevice() {
        val email = "${UUID.randomUUID()}@example.com"
        testMembers.signUp(email = email)
        fun login(password: String) = mockMvc.post("/api/session") { json("""{"email":"$email","password":"$password"}""") }.andReturn().response
        val (mine, other) = List(2) { checkNotNull(login(PASSWORD).getCookie("EODIYA_SESSION")) }
        fun change(current: String, new: String) = mockMvc.put("/api/me/password") {
            cookie(mine)
            json("""{"currentPassword":"$current","newPassword":"$new"}""")
        }.andReturn().response.status

        assertThat(change("wrong-password", "new-password")).isEqualTo(400)
        assertThat(change(PASSWORD, "short")).isEqualTo(400)
        assertThat(statusOfMe(other)).isEqualTo(200)

        assertThat(change(PASSWORD, "new-password")).isEqualTo(204)

        assertThat(statusOfMe(mine) to statusOfMe(other)).isEqualTo(200 to 401)
        assertThat(login(PASSWORD).status to login("new-password").status).isEqualTo(401 to 200)
    }

    @Test
    fun logsOutOnlyMyOtherDevices() {
        val stranger = "${UUID.randomUUID()}@example.com".also { testMembers.signUp(email = it) }
        val email = "${UUID.randomUUID()}@example.com".also { testMembers.signUp(email = it) }
        fun login(who: String) = checkNotNull(mockMvc.post("/api/session") { json("""{"email":"$who","password":"$PASSWORD"}""") }.andReturn().response.getCookie("EODIYA_SESSION"))
        val (mine, second, third) = List(3) { login(email) }
        val strangers = login(stranger)

        mockMvc.delete("/api/me/other-sessions") {
            cookie(mine)
            with(csrf())
        }.andExpect { status { isNoContent() } }

        assertThat(listOf(mine, second, third, strangers).map(::statusOfMe)).containsExactly(200, 401, 401, 200)
    }

    private fun statusOfMe(device: Cookie) = mockMvc.get("/api/me") { cookie(device) }.andReturn().response.status

    @Test
    fun withdrawingLogsOutEverywhereAndFreesTheEmail() {
        val email = "${UUID.randomUUID()}@example.com"
        val member = testMembers.signUp(email = email)
        fun login() = mockMvc.post("/api/session") { json("""{"email":"$email","password":"$PASSWORD"}""") }.andReturn().response
        val devices = List(2) { checkNotNull(login().getCookie("EODIYA_SESSION")) }
        fun withdraw(password: String) = mockMvc.post("/api/me/withdrawal") {
            cookie(devices.first())
            json("""{"password":"$password"}""")
        }

        withdraw("wrong-password").andExpect { status { isBadRequest() } }
        withdraw(PASSWORD).andExpect { status { isNoContent() } }

        devices.forEach { device -> mockMvc.get("/api/me") { cookie(device) }.andExpect { status { isUnauthorized() } } }
        assertThat(login().status).isEqualTo(401)
        assertThat(testMembers.signUp(email = email)).isNotEqualTo(member)
    }

    @Test
    fun concurrentSignUpWithSameEmailCreatesOneMember() {
        val email = "${UUID.randomUUID()}@example.com"
        requestCode(email, "SIGN_UP")
        val code = testMailbox.codeTo(email)

        val created = Executors.newFixedThreadPool(4).use { pool ->
            pool.invokeAll((1..4).map { Callable { runCatching { signUpUseCase.signUp(SignUpCommand(email, PASSWORD, "민", code)) }.isSuccess } }).count { it.get() }
        }

        assertThat(created).isEqualTo(1)
    }

    private fun requestCode(email: String, purpose: String) = mockMvc.post("/api/email-codes") { json("""{"email":"$email","purpose":"$purpose"}""") }.andExpect { status { isNoContent() } }

    private fun MockHttpServletRequestDsl.json(body: String) {
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private companion object {
        const val PASSWORD = "correct-horse"
    }
}
