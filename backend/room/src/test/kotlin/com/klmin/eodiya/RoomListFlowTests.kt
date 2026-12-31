package com.klmin.eodiya

import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.chat.application.port.`in`.DeleteMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.domain.Room
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class RoomListFlowTests {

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
    private lateinit var manageBlocksUseCase: ManageBlocksUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @Autowired
    private lateinit var deleteMessageUseCase: DeleteMessageUseCase

    private val owner by lazy { testMembers.signUp("방장") }
    private val friend by lazy { testMembers.signUp("친구") }
    private val room: Room by lazy { openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room.also { joinRoomUseCase.join(it.inviteCode.value, friend) } }

    @Test
    fun showsTheLastMessageTheMemberCanRead() {
        send(owner, "들어오기 전")
        val newcomer = testMembers.signUp("동생")
        joinRoomUseCase.join(room.inviteCode.value, newcomer)
        assertThat(lastMessages(newcomer)).isEqualTo(listOf(null))
        assertThat(lastMessages(owner)).containsExactly("방장: 들어오기 전")

        send(friend, "비밀번호 1234")
        listOf(owner, friend, newcomer).forEach { assertThat(lastMessages(it)).containsExactly("친구: 비밀번호 1234") }

        manageBlocksUseCase.block(Block(owner, friend))
        assertThat(lastMessages(owner)).containsExactly("친구:  blocked")
        deleteMessageUseCase.delete(room.id, 2, friend)
        assertThat(lastMessages(newcomer)).containsExactly("친구:  deleted")

        // 나갔다 다시 들어오면 앞의 것은 보이지 않는다
        leaveRoomUseCase.leave(room.id, newcomer)
        assertThat(lastMessages(newcomer)).isEmpty()
        joinRoomUseCase.join(room.inviteCode.value, newcomer)
        assertThat(lastMessages(newcomer)).isEqualTo(listOf(null))
    }

    @Test
    fun eachRoomShowsItsOwnLastMessage() {
        send(owner, "첫 방 1")
        send(friend, "첫 방 2")
        val second = openRoomUseCase.open(OpenRoomCommand(owner, "둘째")).room
        openRoomUseCase.open(OpenRoomCommand(owner, "빈 방"))
        // 다른 방의 같은 번호와 섞이지 않는다
        sendMessageUseCase.send(SendMessageCommand(second.id, owner, "둘째 방 1"))

        assertThat(lastMessages(owner)).containsExactly("방장: 둘째 방 1", null, "친구: 첫 방 2")
    }

    private fun send(sender: UUID, text: String) = sendMessageUseCase.send(SendMessageCommand(room.id, sender, text))

    private fun lastMessages(member: UUID): List<String?> {
        val body = mockMvc.get("/api/rooms") { with(authentication(UsernamePasswordAuthenticationToken.authenticated(member, null, emptyList()))) }.andReturn().response.contentAsByteArray
        return jsonMapper.readTree(body)["rooms"].toList().map { it["lastMessage"]?.shown() }
    }

    private fun JsonNode.shown() = "${this["senderNickname"].asString()}: ${this["text"].asString()}" + listOf("blocked", "deleted").filter { this[it].asBoolean() }.joinToString("") { " $it" }
}
