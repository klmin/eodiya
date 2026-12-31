package com.klmin.eodiya

import com.klmin.eodiya.block.application.port.`in`.ListBlockedQuery
import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SearchMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.room.application.port.`in`.GetPresenceUseCase
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.testing.EventExamples
import com.klmin.eodiya.testing.WalEvents
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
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
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class BlockFlowTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var openRoomUseCase: OpenRoomUseCase

    @Autowired
    private lateinit var joinRoomUseCase: JoinRoomUseCase

    @Autowired
    private lateinit var getPresenceUseCase: GetPresenceUseCase

    @Autowired
    private lateinit var readMessagesUseCase: ReadMessagesUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @Autowired
    private lateinit var manageBlocksUseCase: ManageBlocksUseCase

    private lateinit var wal: WalEvents

    @BeforeEach
    fun openWal() {
        wal = WalEvents(jdbcClient, "block_flow_tests")
    }

    @AfterEach
    fun closeWal() = wal.close()

    @Test
    fun hidesMessagesOnlyFromTheOneWhoBlocked() {
        val (me, friend, roomId) = roomOfTwo()
        sendMessageUseCase.send(SendMessageCommand(roomId, friend, "비밀이야기"))

        assertThat(call(HttpMethod.PUT, "/api/me/blocks/$friend", me).first).isEqualTo(204)

        val hidden = messages(roomId, me).single()
        assertThat(hidden["blocked"].asBoolean()).isTrue()
        assertThat(hidden["text"].asString()).isEmpty()
        assertThat(messages(roomId, friend).single()["text"].asString()).isEqualTo("비밀이야기")
        // 상대에게는 차단했다는 것이 보이지 않는다
        assertThat(blockedInRoom(roomId, me)).containsExactly(friend.toString())
        assertThat(blockedInRoom(roomId, friend)).isEmpty()

        assertThat(call(HttpMethod.DELETE, "/api/me/blocks/$friend", me).first).isEqualTo(204)
        assertThat(messages(roomId, me).single()["text"].asString()).isEqualTo("비밀이야기")
    }

    // 찾은 자리만 보여도 그 말을 했다는 것을 알 수 있다
    @Test
    fun searchDoesNotFindBlockedMessages() {
        val (me, friend, roomId) = roomOfTwo()
        sendMessageUseCase.send(SendMessageCommand(roomId, friend, "비밀이야기"))
        fun search(member: UUID) = readMessagesUseCase.search(SearchMessagesQuery(roomId, member, "비밀", null)).messages
        assertThat(search(me)).hasSize(1)

        manageBlocksUseCase.block(Block(me, friend))

        assertThat(search(me)).isEmpty()
        assertThat(search(friend)).hasSize(1)
    }

    @Test
    fun hidesBlockedMessagesInsideRepliesToo() {
        val (me, friend, roomId) = roomOfTwo()
        val other = testMembers.signUp()
        joinRoomUseCase.join(inviteCode(roomId, me), other)
        sendMessageUseCase.send(SendMessageCommand(roomId, friend, "비밀이야기"))
        sendMessageUseCase.send(SendMessageCommand(roomId, other, "그렇구나", replyToSeq = 1))
        sendMessageUseCase.send(SendMessageCommand(roomId, friend, "맞아", replyToSeq = 2))
        manageBlocksUseCase.block(Block(me, friend))

        val (_, replied, blocked) = messages(roomId, me)
        assertThat(replied["replyTo"]["blocked"].asBoolean()).isTrue()
        assertThat(replied["replyTo"]["text"].asString()).isEmpty()
        assertThat(blocked.has("replyTo")).isFalse()
        assertThat(messages(roomId, other)[1]["replyTo"]["text"].asString()).isEqualTo("비밀이야기")
    }

    @Test
    fun doesNotNotifyTheOneWhoBlocked() {
        val (me, friend, roomId) = roomOfTwo()
        val other = testMembers.signUp()
        joinRoomUseCase.join(inviteCode(roomId, me), other)
        manageBlocksUseCase.block(Block(me, friend))

        sendMessageUseCase.send(SendMessageCommand(roomId, friend, "안녕"))
        sendMessageUseCase.send(SendMessageCommand(roomId, me, "안녕"))

        assertThat(wal.take("message-sent.v1").map { event -> event["recipientIds"].toList().map { it.asString() }.toSet() })
            .containsExactly(setOf(other.toString()), setOf(friend.toString(), other.toString()))
    }

    // 열려 있는 화면의 위치를 바로 지우려면 같이 있는 방을 모두 알려야 한다
    @Test
    fun tellsLocationWhenVisibilityChanges() {
        val (me, friend, roomId) = roomOfTwo()
        openRoomUseCase.open(OpenRoomCommand(me, "혼자 있는 방"))

        repeat(2) { manageBlocksUseCase.block(Block(me, friend)) }
        assertThat(getPresenceUseCase.getPresence(roomId).blocks).containsExactly(Block(me, friend))
        repeat(2) { manageBlocksUseCase.unblock(Block(me, friend)) }
        assertThat(getPresenceUseCase.getPresence(roomId).blocks).isEmpty()

        val changed = jsonMapper.readTree(EventExamples.visibilityChanged(roomId))
        assertThat(wal.take("visibility-changed.v1")).containsExactly(changed, changed)
    }

    @Test
    fun listsBlockedMembersPageByPage() {
        val me = testMembers.signUp()
        val blocked = listOf("하나", "둘", "셋").map(testMembers::signUp)
        blocked.forEach { manageBlocksUseCase.block(Block(me, it)) }

        val first = json(HttpMethod.GET, "/api/me/blocks?size=2", me)
        val second = json(HttpMethod.GET, "/api/me/blocks?size=2&cursor=${first["nextCursor"].asString()}", me)

        assertThat((first["members"].toList() + second["members"].toList()).map { it["memberId"].asString() }).containsExactlyInAnyOrderElementsOf(blocked.map(UUID::toString))
        assertThat(second["nextCursor"].isNull).isTrue()
        assertThat(json(HttpMethod.GET, "/api/me/blocks", blocked.first())["members"].toList()).isEmpty()
    }

    @Test
    fun rejectsSelfAndUnknownMembers() {
        val me = testMembers.signUp()
        assertThat(call(HttpMethod.PUT, "/api/me/blocks/$me", me).first).isEqualTo(400)
        assertThat(call(HttpMethod.PUT, "/api/me/blocks/${UUID.randomUUID()}", me).first).isEqualTo(404)
    }

    // 메시지는 탈퇴해도 남으므로(ADR 0011), 차단까지 지우면 가려 둔 내용이 다시 보인다
    @Test
    fun withdrawalForgetsOnlyTheBlocksTheyMade() {
        val (me, friend, roomId) = roomOfTwo()
        sendMessageUseCase.send(SendMessageCommand(roomId, friend, "비밀이야기"))
        manageBlocksUseCase.block(Block(me, friend))
        manageBlocksUseCase.block(Block(friend, testMembers.signUp()))

        testMembers.withdraw(friend)

        assertThat(messages(roomId, me).single()["text"].asString()).isEmpty()
        assertThat(manageBlocksUseCase.list(ListBlockedQuery(me, null, 10)).members.single().nickname).isEqualTo("탈퇴한 회원")
        assertThat(manageBlocksUseCase.list(ListBlockedQuery(friend, null, 10)).members).isEmpty()
    }

    // 참여와 차단이 함께 없어지는 순간에 물어도, 차단 없이 두 사람만 보이는 답이 나가면 위치가 새어 나간다
    @Test
    fun presenceNeverMissesTheBlockWhileTheBlockerWithdraws() {
        repeat(30) {
            val (me, friend, roomId) = roomOfTwo()
            manageBlocksUseCase.block(Block(friend, me))
            Executors.newSingleThreadExecutor().use { pool ->
                val leaked = pool.submit(
                    Callable {
                        generateSequence { getPresenceUseCase.getPresence(roomId) }
                            .onEach { if (it.participants.size == 2) assertThat(it.blocks).isNotEmpty() }
                            .first { it.participants.size == 1 }
                    },
                )
                testMembers.withdraw(friend)
                leaked.get(10, TimeUnit.SECONDS)
            }
        }
    }

    private fun roomOfTwo(): Triple<UUID, UUID, UUID> {
        val (me, friend) = testMembers.signUp("나") to testMembers.signUp("친구")
        val room = openRoomUseCase.open(OpenRoomCommand(me, "가족")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)
        return Triple(me, friend, room.id)
    }

    private fun inviteCode(roomId: UUID, member: UUID) = json(HttpMethod.GET, "/api/rooms/$roomId", member)["inviteCode"].asString()

    private fun messages(roomId: UUID, member: UUID) = json(HttpMethod.GET, "/api/rooms/$roomId/messages", member)["messages"].toList()

    private fun blockedInRoom(roomId: UUID, member: UUID) = json(HttpMethod.GET, "/api/rooms/$roomId", member)["participants"].toList().filter { it["blocked"].asBoolean() }.map { it["memberId"].asString() }

    private fun json(method: HttpMethod, path: String, member: UUID): JsonNode = jsonMapper.readTree(call(method, path, member).second)

    private fun call(method: HttpMethod, path: String, member: UUID): Pair<Int, String> = mockMvc.request(method, path) {
        with(authentication(UsernamePasswordAuthenticationToken.authenticated(member, null, emptyList())))
        with(csrf())
    }.andReturn().response.let { it.status to it.contentAsString }
}
