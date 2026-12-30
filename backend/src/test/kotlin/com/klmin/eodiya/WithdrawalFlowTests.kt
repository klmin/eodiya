package com.klmin.eodiya

import com.klmin.eodiya.TestMembers.Companion.PASSWORD
import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.common.error.NotFoundException
import com.klmin.eodiya.location.application.port.`in`.ShareLocationUseCase
import com.klmin.eodiya.location.application.port.`in`.StartSharingCommand
import com.klmin.eodiya.location.domain.SharingPeriod
import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.member.application.port.`in`.ManageAccountUseCase
import com.klmin.eodiya.member.application.port.`in`.WithdrawCommand
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ListMyRoomsQuery
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.domain.Room
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertAll
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** 탈퇴가 방, 위치, 대화, 로그인에 미치는 일을 DB 와 Redis 까지 이어서 확인한다. */
// 세션 쿠키 이름은 내장 톰캣에 적용되므로 실제 서버 환경으로 띄운다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class WithdrawalFlowTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var manageAccountUseCase: ManageAccountUseCase

    @Autowired
    private lateinit var openRoomUseCase: OpenRoomUseCase

    @Autowired
    private lateinit var joinRoomUseCase: JoinRoomUseCase

    @Autowired
    private lateinit var getRoomUseCase: GetRoomUseCase

    @Autowired
    private lateinit var shareLocationUseCase: ShareLocationUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @Autowired
    private lateinit var readMessagesUseCase: ReadMessagesUseCase

    @Test
    fun withdrawingLeavesEveryRoomStopsSharingAndLogsOut() {
        val email = "${UUID.randomUUID()}@example.com"
        val member = testMembers.signUp(email = email)
        val friend = testMembers.signUp("친구")
        val shared = open(member)
        joinRoomUseCase.join(shared.inviteCode.value, friend)
        val alone = open(member)
        shareLocationUseCase.start(StartSharingCommand(shared.id, member, SharingPeriod.ONE_HOUR, "Asia/Seoul"))
        sendMessageUseCase.send(SendMessageCommand(shared.id, member, "안녕"))
        val devices = List(2) { checkNotNull(login(email).getCookie("EODIYA_SESSION")) }
        fun withdraw(password: String) = mockMvc.post("/api/me/withdrawal") {
            cookie(devices.first())
            json("""{"password":"$password"}""")
        }

        withdraw("wrong-password").andExpect { status { isBadRequest() } }
        withdraw(PASSWORD).andExpect { status { isNoContent() } }

        devices.forEach { device -> mockMvc.get("/api/me") { cookie(device) }.andExpect { status { isUnauthorized() } } }
        assertThat(login(email).status).isEqualTo(401)
        assertThat(getRoomUseCase.getRoom(shared.id, friend).room).satisfies({
            assertThat(it.ownerId).isEqualTo(friend)
            assertThat(it.participants).hasSize(1)
        })
        assertThatThrownBy { joinRoomUseCase.getInvitation(alone.inviteCode.value) }.hasMessageContaining("방을 찾을 수 없습니다")
        assertThat(shareLocationUseCase.getActiveSharings(member)).isEmpty()
        val message = readMessagesUseCase.list(ListMessagesQuery(shared.id, friend, MessageCursor.Before(null), 10)).messages.single()
        assertThat(message.message.text).isEqualTo("안녕")
        assertThat(message.senderNickname).isEqualTo("탈퇴한 회원")
        assertThat(testMembers.signUp(email = email)).isNotEqualTo(member)
    }

    // 탈퇴와 겹친 참여, 메시지, 다른 사람의 나가기가 서로 기다리다 실패하거나 탈퇴한 사람을 방에 남기면 안 된다
    @Test
    fun withdrawingWhileJoiningAndChattingLeavesNobodyBehind() {
        repeat(15) {
            val member = testMembers.signUp()
            val friend = testMembers.signUp("친구")
            val mine = open(member)
            joinRoomUseCase.join(mine.inviteCode.value, friend)
            val other = open(friend)
            val ghost = open(friend)
            joinRoomUseCase.join(ghost.inviteCode.value, member)

            val errors = Executors.newVirtualThreadPerTaskExecutor().use { executor ->
                listOf<() -> Any>(
                    { manageAccountUseCase.withdraw(WithdrawCommand(member, PASSWORD)) },
                    { joinRoomUseCase.join(other.inviteCode.value, member) },
                    { openRoomUseCase.open(OpenRoomCommand(member, "새 방")) },
                    { sendMessageUseCase.send(SendMessageCommand(mine.id, member, "안녕")) },
                    { sendMessageUseCase.send(SendMessageCommand(ghost.id, member, "안녕")) },
                ).map { action -> executor.submit(Callable { runCatching { action() }.exceptionOrNull() }) }.map { it.get() }
            }

            assertAll(
                { assertThat(errors.first()).isNull() },
                { assertThat(errors.drop(1).filterNotNull()).allMatch { it is NotFoundException } },
                { assertThat(getRoomUseCase.listMyRooms(ListMyRoomsQuery(member, null, 10)).rooms).isEmpty() },
            )
        }
    }

    @Test
    fun withdrawnMemberCannotJoinOrOpen() {
        val member = testMembers.signUp()
        val room = open(testMembers.signUp("친구"))
        manageAccountUseCase.withdraw(WithdrawCommand(member, PASSWORD))

        assertThatThrownBy { joinRoomUseCase.join(room.inviteCode.value, member) }.isInstanceOf(MemberNotFoundException::class.java)
        assertThatThrownBy { open(member) }.isInstanceOf(MemberNotFoundException::class.java)
    }

    @Test
    fun renamingShowsInRooms() {
        val email = "${UUID.randomUUID()}@example.com"
        val member = testMembers.signUp(email = email)
        val room = open(member)
        val session = checkNotNull(login(email).getCookie("EODIYA_SESSION"))
        fun rename(nickname: String) = mockMvc.put("/api/me/nickname") {
            cookie(session)
            json("""{"nickname":"$nickname"}""")
        }

        rename(" ").andExpect { status { isBadRequest() } }
        rename("새 이름").andExpect {
            status { isOk() }
            jsonPath("$.nickname") { value("새 이름") }
        }

        assertThat(getRoomUseCase.getRoom(room.id, member).nicknames).containsEntry(member, "새 이름")
    }

    private fun open(owner: UUID): Room = openRoomUseCase.open(OpenRoomCommand(owner, "우리 가족")).room

    private fun login(email: String) = mockMvc.post("/api/session") { json("""{"email":"$email","password":"$PASSWORD"}""") }.andReturn().response

    private fun MockHttpServletRequestDsl.json(body: String) {
        contentType = MediaType.APPLICATION_JSON
        content = body
        with(csrf())
    }
}
