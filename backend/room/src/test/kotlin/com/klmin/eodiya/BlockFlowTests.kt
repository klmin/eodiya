package com.klmin.eodiya

import com.klmin.eodiya.block.application.port.`in`.ListBlockedQuery
import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.domain.Block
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

    @Test
    fun withdrawalForgetsBlocksInBothDirections() {
        val (me, friend) = roomOfTwo()
        val other = testMembers.signUp()
        manageBlocksUseCase.block(Block(me, friend))
        manageBlocksUseCase.block(Block(friend, other))

        testMembers.withdraw(friend)

        listOf(me, friend).forEach { assertThat(manageBlocksUseCase.list(ListBlockedQuery(it, null, 10)).members).isEmpty() }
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
