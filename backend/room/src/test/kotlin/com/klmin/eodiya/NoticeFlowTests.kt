package com.klmin.eodiya

import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.chat.application.port.`in`.DeleteMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ManageRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.domain.Room
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class NoticeFlowTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var openRoomUseCase: OpenRoomUseCase

    @Autowired
    private lateinit var joinRoomUseCase: JoinRoomUseCase

    @Autowired
    private lateinit var leaveRoomUseCase: LeaveRoomUseCase

    @Autowired
    private lateinit var manageRoomUseCase: ManageRoomUseCase

    @Autowired
    private lateinit var manageBlocksUseCase: ManageBlocksUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @Autowired
    private lateinit var deleteMessageUseCase: DeleteMessageUseCase

    @Autowired
    private lateinit var readMessagesUseCase: ReadMessagesUseCase

    private val owner by lazy { testMembers.signUp("방장") }
    private val friend by lazy { testMembers.signUp("친구") }
    private val room: Room by lazy { openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room.also { joinRoomUseCase.join(it.inviteCode.value, friend) } }

    @Test
    fun anyoneInTheRoomPinsOneMessageAndTheRoomIsTold() {
        send(owner, "강남역 2번 출구")
        send(owner, "7시")
        assertThat(notice(owner)).isNull()

        repeat(2) { assertThat(pin(friend, 1)).isEqualTo(204) }
        assertThat(notice(owner)).isEqualTo("강남역 2번 출구")
        assertThat(pin(owner, 2)).isEqualTo(204)
        assertThat(notice(friend)).isEqualTo("7시")

        // 그사이 다른 것으로 바뀌었으면 내리지 않는다
        assertThat(unpin(friend, 1)).isEqualTo(204)
        assertThat(notice(friend)).isEqualTo("7시")
        repeat(2) { assertThat(unpin(friend, 2)).isEqualTo(204) }
        assertThat(notice(owner)).isNull()

        val said = readMessagesUseCase.list(ListMessagesQuery(room.id, owner, MessageCursor.After(2), 50)).messages
        assertThat(said.map { Triple(it.senderNickname, it.message.text, it.replyTo?.message?.seq) }).containsExactly(
            Triple("친구", "📌 공지로 걸었어요.", 1L),
            Triple("방장", "📌 공지로 걸었어요.", 2L),
            Triple("친구", "📌 공지를 내렸어요.", 2L),
        )
    }

    @Test
    fun isSeenOnlyByWhoSeesTheMessage() {
        send(friend, "우리집 앞")
        pin(owner, 1)
        val newcomer = testMembers.signUp()
        assertThat(call(HttpMethod.GET, newcomer, "notice").status).isEqualTo(404)
        joinRoomUseCase.join(room.inviteCode.value, newcomer)
        assertThat(notice(newcomer)).isNull()

        manageBlocksUseCase.block(Block(owner, friend))
        assertThat(notice(owner)).isNull()
        assertThat(notice(friend)).isEqualTo("우리집 앞")
        manageBlocksUseCase.unblock(Block(owner, friend))
        assertThat(notice(owner)).isEqualTo("우리집 앞")

        leaveRoomUseCase.leave(room.id, friend)
        assertThat(call(HttpMethod.GET, friend, "notice").status).isEqualTo(404)
        assertThat(notice(owner)).isEqualTo("우리집 앞")
    }

    @Test
    fun onlyWhatTheMemberCanReadIsPinnedOrTakenDown() {
        send(owner, "들어오기 전")
        pin(owner, 1)
        val newcomer = testMembers.signUp()
        listOf(pin(newcomer, 1), unpin(newcomer, 1)).forEach { assertThat(it).isEqualTo(404) }
        joinRoomUseCase.join(room.inviteCode.value, newcomer)
        listOf(pin(newcomer, 1), unpin(newcomer, 1)).forEach { assertThat(it).isEqualTo(404) }
        listOf(Long.MIN_VALUE, 0, 99, Long.MAX_VALUE).forEach { assertThat(pin(owner, it)).isEqualTo(404) }

        manageBlocksUseCase.block(Block(friend, owner))
        listOf(pin(friend, 1), unpin(friend, 1)).forEach { assertThat(it).isEqualTo(404) }
        assertThat(notice(owner)).isEqualTo("들어오기 전")
    }

    @Test
    fun deletingTheMessageTakesItDown() {
        send(owner, "비밀번호 1234")
        pin(friend, 1)

        deleteMessageUseCase.delete(room.id, 1, owner)

        assertThat(notice(friend)).isNull()
        assertThat(pin(owner, 1)).isEqualTo(404)
        // 걸어 둔 채로도 방을 없앨 수 있다
        send(owner, "안녕")
        assertThat(pin(owner, 3)).isEqualTo(204)
        manageRoomUseCase.delete(room.id, owner)
    }

    private fun send(sender: UUID, text: String) = sendMessageUseCase.send(SendMessageCommand(room.id, sender, text))

    private fun pin(member: UUID, seq: Long) = call(HttpMethod.PUT, member, "messages/$seq/notice").status

    private fun unpin(member: UUID, seq: Long) = call(HttpMethod.DELETE, member, "messages/$seq/notice").status

    private fun notice(member: UUID): String? = jsonMapper.readTree(call(HttpMethod.GET, member, "notice").contentAsByteArray)["notice"]?.get("text")?.asString()

    private fun call(method: HttpMethod, member: UUID, path: String) = mockMvc.request(method, "/api/rooms/${room.id}/$path") {
        with(authentication(UsernamePasswordAuthenticationToken.authenticated(member, null, emptyList())))
        with(csrf())
    }.andReturn().response
}
