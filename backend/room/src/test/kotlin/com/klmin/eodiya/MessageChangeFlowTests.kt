package com.klmin.eodiya

import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.chat.application.port.`in`.DeleteMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.room.application.port.`in`.GetPresenceUseCase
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
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class MessageChangeFlowTests {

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
    private lateinit var getPresenceUseCase: GetPresenceUseCase

    @Autowired
    private lateinit var manageBlocksUseCase: ManageBlocksUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @Autowired
    private lateinit var deleteMessageUseCase: DeleteMessageUseCase

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    private val owner by lazy { testMembers.signUp("방장") }
    private val friend by lazy { testMembers.signUp("친구") }
    private val room: Room by lazy { openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room.also { joinRoomUseCase.join(it.inviteCode.value, friend) } }

    @Test
    fun eachMemberReactsOncePerMessage() {
        send(owner, "7시에 봐요")
        assertThat(reactions(owner)).isEmpty()

        react(friend, 1, "OK")
        assertThat(react(owner, 1, "OK").status).isEqualTo(200)
        assertThat(reactions(friend)).containsExactly("OK 방장,친구 mine")
        // 다른 것을 하면 바뀌고, 정해 둔 순서로 보인다
        val changed = react(friend, 1, "THUMBS_UP")
        assertThat(shown(jsonMapper.readTree(changed.contentAsByteArray))).containsExactly("THUMBS_UP 친구 mine", "OK 방장")
        assertThat(reactions(owner)).containsExactly("THUMBS_UP 친구", "OK 방장 mine")

        repeat(2) { assertThat(call(HttpMethod.DELETE, friend, "messages/1/reaction").status).isEqualTo(200) }
        assertThat(reactions(owner)).containsExactly("OK 방장 mine")
        // 바뀐 것만 센다. 새 메시지가 아니므로 번호는 그대로다
        val presence = getPresenceUseCase.getPresence(room.id)
        assertThat(presence.reactionChangeCount to presence.latestMessageSeq).isEqualTo(4L to 1L)

        listOf("WOW", "").forEach { assertThat(react(owner, 1, it).status).isEqualTo(400) }
        assertThat(call(HttpMethod.PUT, owner, "messages/1/reaction", "{}").status).isEqualTo(400)
    }

    @Test
    fun onlyWhatTheMemberCanReadIsReactedTo() {
        send(owner, "들어오기 전")
        val newcomer = testMembers.signUp()
        assertThat(react(newcomer, 1, "OK").status).isEqualTo(404)
        joinRoomUseCase.join(room.inviteCode.value, newcomer)
        assertThat(react(newcomer, 1, "OK").status).isEqualTo(404)
        listOf(0, 99, Long.MAX_VALUE).forEach { assertThat(react(owner, it, "OK").status).isEqualTo(404) }

        manageBlocksUseCase.block(Block(friend, owner))
        assertThat(react(friend, 1, "OK").status).isEqualTo(404)
        assertThat(getPresenceUseCase.getPresence(room.id).reactionChangeCount).isZero()
    }

    @Test
    fun hidesReactionsWithTheMessageAndOfBlockedMembers() {
        val other = testMembers.signUp("동생")
        joinRoomUseCase.join(room.inviteCode.value, other)
        send(owner, "7시에 봐요")
        listOf(friend, other).forEach { react(it, 1, "HEART") }

        manageBlocksUseCase.block(Block(owner, friend))
        assertThat(reactions(owner)).containsExactly("HEART 동생")
        assertThat(reactions(other)).containsExactly("HEART 동생,친구 mine")
        manageBlocksUseCase.block(Block(other, owner))
        assertThat(reactions(other)).isEmpty()

        // 나가도 메시지처럼 남고, 메시지를 지우면 함께 지운다
        leaveRoomUseCase.leave(room.id, other)
        assertThat(reactions(friend)).containsExactly("HEART 동생,친구 mine")
        deleteMessageUseCase.delete(room.id, 1, owner)
        assertThat(reactions(friend)).isEmpty()
        assertThat(jdbcClient.sql("select count(*) from message_reactions where room_id = ?").param(room.id).query(Int::class.java).single()).isZero()
    }

    @Test
    fun editingShowsEverywhereWithoutANewMessage() {
        send(owner, "7시에 바요")
        sendMessageUseCase.send(SendMessageCommand(room.id, friend, "네", replyToSeq = 1))

        val edited = edit(owner, 1, "7시에 봐요")
        assertThat(edited.status).isEqualTo(200)
        assertThat(jsonMapper.readTree(edited.contentAsByteArray)["text"].asString()).isEqualTo("7시에 봐요")
        // 같은 글은 바뀐 것이 아니다
        assertThat(edit(owner, 1, "7시에 봐요").status).isEqualTo(200)

        val (first, reply) = messages(friend)
        assertThat(first["text"].asString() to first["edited"].asBoolean()).isEqualTo("7시에 봐요" to true)
        assertThat(reply["replyTo"]["text"].asString()).isEqualTo("7시에 봐요")
        assertThat(reply["edited"].asBoolean()).isFalse()
        val presence = getPresenceUseCase.getPresence(room.id)
        assertThat(presence.reactionChangeCount to presence.latestMessageSeq).isEqualTo(1L to 2L)

        manageBlocksUseCase.block(Block(friend, owner))
        assertThat(messages(friend).first()["edited"].asBoolean()).isFalse()
    }

    @Test
    fun rejectsEditingWhatIsNotMineOrTooOld() {
        send(owner, "들어오기 전")
        val newcomer = testMembers.signUp()
        assertThat(edit(newcomer, 1, "바꿈").status).isEqualTo(404)
        joinRoomUseCase.join(room.inviteCode.value, newcomer)
        assertThat(edit(newcomer, 1, "바꿈").status).isEqualTo(404)
        assertThat(edit(friend, 1, "바꿈").status).isEqualTo(403)
        listOf(" ", "가".repeat(1001)).forEach { assertThat(edit(owner, 1, it).status).isEqualTo(400) }

        jdbcClient.sql("update chat_messages set sent_at = sent_at - interval '15 minutes' where room_id = ?").param(room.id).update()
        assertThat(edit(owner, 1, "바꿈").status).isEqualTo(409)

        send(owner, "지울 것")
        deleteMessageUseCase.delete(room.id, 2, owner)
        assertThat(edit(owner, 2, "되살리기").status).isEqualTo(404)
        assertThat(messages(owner).map { it["text"].asString() }).containsExactly("들어오기 전", "")
        assertThat(getPresenceUseCase.getPresence(room.id).reactionChangeCount).isZero()
    }

    private fun edit(member: UUID, seq: Long, text: String) = call(HttpMethod.PUT, member, "messages/$seq", """{"text":"$text"}""")

    private fun messages(member: UUID): List<JsonNode> = jsonMapper.readTree(call(HttpMethod.GET, member, "messages").contentAsByteArray)["messages"].toList()

    private fun send(sender: UUID, text: String) = sendMessageUseCase.send(SendMessageCommand(room.id, sender, text))

    private fun react(member: UUID, seq: Long, reaction: String) = call(HttpMethod.PUT, member, "messages/$seq/reaction", """{"reaction":"$reaction"}""")

    private fun reactions(member: UUID): List<String> = shown(messages(member).first())

    private fun shown(message: JsonNode) = message["reactions"].toList().map { r -> "${r["reaction"].asString()} ${r["nicknames"].joinToString(",") { it.asString() }}${if (r["mine"].asBoolean()) " mine" else ""}" }

    private fun call(method: HttpMethod, member: UUID, path: String, json: String? = null) = mockMvc.request(method, "/api/rooms/${room.id}/$path") {
        with(authentication(UsernamePasswordAuthenticationToken.authenticated(member, null, emptyList())))
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        json?.let { content = it }
    }.andReturn().response
}
