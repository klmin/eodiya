package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.SignUpCommand
import com.klmin.eodiya.member.application.port.`in`.SignUpUseCase
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.domain.Room
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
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
    private lateinit var jsonMapper: JsonMapper

    @Autowired
    private lateinit var signUpUseCase: SignUpUseCase

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var testMailbox: TestMailbox

    @Autowired
    private lateinit var openRoomUseCase: OpenRoomUseCase

    @Autowired
    private lateinit var joinRoomUseCase: JoinRoomUseCase

    @Autowired
    private lateinit var getRoomUseCase: GetRoomUseCase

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

    private fun requestCode(email: String, purpose: String) = mockMvc.post("/api/email-codes") { json("""{"email":"$email","purpose":"$purpose"}""") }.andExpect { status { isNoContent() } }

    @Test
    fun changesNeedCsrfTokenAndReadsNeedLogin() {
        mockMvc.post("/api/session") {
            contentType = MediaType.APPLICATION_JSON
            content = "{}"
        }.andExpect { status { isForbidden() } }
        mockMvc.get("/api/rooms").andExpect {
            status { isUnauthorized() }
            header { exists("Set-Cookie") }
        }
    }

    @Test
    fun outsidersCannotSeeOrTouchTheRoom() {
        val owner = member()
        val outsider = member()
        val room = openRoom(owner)
        val id = room["id"].asString()

        mockMvc.get("/api/rooms/$id") { with(login(outsider)) }.andExpect { status { isNotFound() } }
        mockMvc.delete("/api/rooms/$id") {
            with(login(outsider))
            with(csrf())
        }.andExpect { status { isNotFound() } }
        mockMvc.delete("/api/rooms/$id/participants/me") {
            with(login(outsider))
            with(csrf())
        }.andExpect { status { isNotFound() } }
    }

    @Test
    fun joinByInvitationThenLeaveThenDelete() {
        val owner = member("방장")
        val friend = member("친구")
        val room = openRoom(owner)
        val id = room["id"].asString()
        val code = room["inviteCode"].asString()

        mockMvc.get("/api/invitations/$code") { with(login(friend)) }.andExpect {
            status { isOk() }
            jsonPath("$.ownerNickname") { value("방장") }
            jsonPath("$.participantCount") { value(1) }
        }
        mockMvc.post("/api/invitations/$code/participants") {
            with(login(friend))
            with(csrf())
        }.andExpect {
            status { isOk() }
            jsonPath("$.participants[1].nickname") { value("친구") }
        }
        mockMvc.delete("/api/rooms/$id") {
            with(login(friend))
            with(csrf())
        }.andExpect { status { isForbidden() } }
        mockMvc.delete("/api/rooms/$id/participants/me") {
            with(login(friend))
            with(csrf())
        }.andExpect { status { isNoContent() } }
        mockMvc.get("/api/rooms/$id") { with(login(friend)) }.andExpect { status { isNotFound() } }

        mockMvc.delete("/api/rooms/$id") {
            with(login(owner))
            with(csrf())
        }.andExpect { status { isNoContent() } }
        mockMvc.get("/api/invitations/$code") { with(login(friend)) }.andExpect { status { isNotFound() } }
        mockMvc.post("/api/invitations/$code/participants") {
            with(login(friend))
            with(csrf())
        }.andExpect { status { isNotFound() } }
        mockMvc.get("/api/rooms") { with(login(owner)) }.andExpect { jsonPath("$.rooms.length()") { value(0) } }
    }

    @Test
    fun renewedInviteCodeReplacesTheOldLink() {
        val owner = member()
        val room = openRoom(owner)
        val renewed = body(
            mockMvc.post("/api/rooms/${room["id"].asString()}/invite-code") {
                with(login(owner))
                with(csrf())
            }.andExpect { status { isOk() } }.andReturn().response.contentAsByteArray,
        )

        mockMvc.get("/api/invitations/${room["inviteCode"].asString()}") { with(login(owner)) }.andExpect { status { isNotFound() } }
        mockMvc.get("/api/invitations/${renewed["inviteCode"].asString()}") { with(login(owner)) }.andExpect { status { isOk() } }
    }

    @Test
    fun onlyOwnerRemovesParticipantsAndTheOldLinkDies() {
        val owner = member()
        val friend = member()
        val other = member()
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "귀가")).room
        val code = room.inviteCode.value
        joinRoomUseCase.join(code, friend)
        joinRoomUseCase.join(code, other)
        fun remove(target: UUID, requester: UUID) = mockMvc.delete("/api/rooms/${room.id}/participants/$target") {
            with(login(requester))
            with(csrf())
        }

        remove(other, friend).andExpect { status { isForbidden() } }
        remove(owner, member()).andExpect { status { isNotFound() } }
        remove(owner, owner).andExpect { status { isBadRequest() } }
        val removed = body(remove(friend, owner).andExpect { status { isOk() } }.andReturn().response.contentAsByteArray)

        assertThat(removed["participants"].toList().map { it["memberId"].asString() }).containsExactly("$owner", "$other")
        mockMvc.get("/api/rooms/${room.id}") { with(login(friend)) }.andExpect { status { isNotFound() } }
        mockMvc.post("/api/invitations/$code/participants") {
            with(login(friend))
            with(csrf())
        }.andExpect { status { isNotFound() } }
        // 그 사이 스스로 나간 사람이어도 예전 링크는 막는다
        val again = body(remove(friend, owner).andExpect { status { isOk() } }.andReturn().response.contentAsByteArray)
        assertThat(again["inviteCode"]).isNotEqualTo(removed["inviteCode"])
    }

    @Test
    fun ownerLeavingHandsOverAndLastLeaverRemovesTheRoom() {
        val owner = member()
        val friend = member()
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "귀가")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)

        leave(room.id, owner)
        assertThat(getRoomUseCase.getRoom(room.id, friend).room.ownerId).isEqualTo(friend)
        leave(room.id, friend)
        mockMvc.get("/api/invitations/${room.inviteCode.value}") { with(login(owner)) }.andExpect { status { isNotFound() } }
    }

    private fun leave(roomId: UUID, memberId: UUID) {
        mockMvc.delete("/api/rooms/$roomId/participants/me") {
            with(login(memberId))
            with(csrf())
        }.andExpect { status { isNoContent() } }
    }

    @Test
    fun listsMyRoomsNewestFirstWithCursor() {
        val owner = member()
        val ids = (1..3).map { openRoom(owner)["id"].asString() }

        val first = body(mockMvc.get("/api/rooms?size=2") { with(login(owner)) }.andReturn().response.contentAsByteArray)
        assertThat(first["rooms"].toList().map { it["id"].asString() }).containsExactly(ids[2], ids[1])
        val second = body(
            mockMvc.get("/api/rooms?size=2&cursor=${first["nextCursor"].asString()}") { with(login(owner)) }.andReturn().response.contentAsByteArray,
        )
        assertThat(second["rooms"].toList().map { it["id"].asString() }).containsExactly(ids[0])
        assertThat(second["nextCursor"].isNull).isTrue()
    }

    // 정원 검사는 방 행을 잠근 뒤에 한다. 잠그지 않으면 동시에 들어온 사람이 모두 "자리 있음"을 보고 들어온다
    @Test
    fun concurrentJoinsNeverExceedCapacity() {
        val owner = member()
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "번개")).room
        val newcomers = (1..Room.MAX_PARTICIPANTS + 5).map { member() }

        val joined = Executors.newFixedThreadPool(8).use { pool ->
            pool.invokeAll(newcomers.map { Callable { runCatching { joinRoomUseCase.join(room.inviteCode.value, it) }.isSuccess } }).count { it.get() }
        }

        assertThat(joined).isEqualTo(Room.MAX_PARTICIPANTS - 1)
        assertThat(getRoomUseCase.getRoom(room.id, owner).room.participants).hasSize(Room.MAX_PARTICIPANTS)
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

    private fun member(nickname: String = "민"): UUID = testMembers.signUp(nickname)

    private fun openRoom(owner: UUID): JsonNode = body(
        mockMvc.post("/api/rooms") {
            with(login(owner))
            json("""{"name":"강남역"}""")
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsByteArray,
    )

    private fun login(memberId: UUID) = authentication(UsernamePasswordAuthenticationToken.authenticated(memberId, null, emptyList()))

    private fun body(bytes: ByteArray): JsonNode = jsonMapper.readTree(bytes)

    private fun MockHttpServletRequestDsl.json(body: String) {
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private companion object {
        const val PASSWORD = "correct-horse"
    }
}
