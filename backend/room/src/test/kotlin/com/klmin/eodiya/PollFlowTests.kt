package com.klmin.eodiya

import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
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
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class PollFlowTests {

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
    private lateinit var leaveRoomUseCase: LeaveRoomUseCase

    @Autowired
    private lateinit var manageRoomUseCase: ManageRoomUseCase

    @Autowired
    private lateinit var readMessagesUseCase: ReadMessagesUseCase

    private val owner by lazy { testMembers.signUp("방장") }
    private val friend by lazy { testMembers.signUp("친구") }
    private val room: Room by lazy { openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room.also { joinRoomUseCase.join(it.inviteCode.value, friend) } }

    @Test
    fun everyoneChoosesSeveralAndSeesWhoChoseWhat() {
        assertThat(String(call(HttpMethod.GET, owner).second)).isEqualTo("{}")
        assertThat(open(owner)).isEqualTo(204)
        val id = poll(friend)!!["id"].asString()

        assertThat(vote(owner, id, 0, 1)).isEqualTo(204)
        assertThat(vote(friend, id, 1)).isEqualTo(204)
        assertThat(votes()).containsExactly(setOf(owner), setOf(owner, friend))

        // 다시 고르면 바뀌고, 모두 빼면 거둔다
        assertThat(vote(friend, id, 0)).isEqualTo(204)
        assertThat(vote(owner, id)).isEqualTo(204)
        assertThat(votes()).containsExactly(setOf(friend), emptySet())
        // 고른 것은 말하지 않는다
        assertThat(messages()).containsExactly("🗳️ 투표를 열었어요: 어디서 볼까")
    }

    @Test
    fun leavesTheResultInTheRoom() {
        open(owner)
        val id = poll(owner)!!["id"].asString()
        vote(owner, id, 1)
        vote(friend, id, 1)

        // 둘이 같이 마쳐도 한 번만 말한다
        Executors.newFixedThreadPool(2).use { pool -> pool.invokeAll(listOf(owner, friend).map { Callable { close(it, id) } }).forEach { assertThat(it.get()).isEqualTo(204) } }

        assertThat(poll(owner)).isNull()
        assertThat(messages().drop(1)).containsExactly("🗳️ 투표를 마쳤어요: 어디서 볼까\n· 홍대 2명\n· 강남 0명")
        assertThat(vote(friend, id, 0)).isEqualTo(409)
        assertThat(storedVotes(id)).isZero()

        // 새로 연 투표는 앞의 것과 섞이지 않는다
        open(friend)
        assertThat(vote(owner, id, 0)).isEqualTo(409)
        close(owner, id)
        assertThat(votes()).containsExactly(emptySet(), emptySet())
    }

    @Test
    fun doesNotReplaceTheOneInProgress() {
        val statuses = Executors.newFixedThreadPool(2).use { pool -> pool.invokeAll(listOf(owner, friend).map { Callable { open(it) } }).map { it.get() } }

        assertThat(statuses).containsExactlyInAnyOrder(204, 409)
        assertThat(messages()).hasSize(1)
    }

    @Test
    fun outsidersNeitherSeeNorVote() {
        open(owner)
        val id = poll(owner)!!["id"].asString()
        vote(friend, id, 0)
        leaveRoomUseCase.leave(room.id, friend)

        listOf(friend, testMembers.signUp()).forEach {
            assertThat(call(HttpMethod.GET, it).first).isEqualTo(404)
            assertThat(open(it)).isEqualTo(404)
            assertThat(vote(it, id, 0)).isEqualTo(404)
            assertThat(close(it, id)).isEqualTo(404)
        }
        // 나간 사람이 고른 것은 세지 않는다
        assertThat(votes()).containsExactly(emptySet(), emptySet())
        close(owner, id)
        assertThat(messages().last()).endsWith("· 강남 0명\n· 홍대 0명")
    }

    @Test
    fun rejectsBadInput() {
        listOf("{}", """{"question":" ","options":["a","b"]}""", """{"question":"q","options":["a"]}""", """{"question":"q","options":["a",null]}""", """{"question":"q","options":["a"," a "]}""").forEach {
            assertThat(call(HttpMethod.POST, owner, it).first).describedAs(it).isEqualTo(400)
        }
        open(owner)
        val id = poll(owner)!!["id"].asString()
        listOf("{}", """{"choices":[2]}""", """{"choices":[-1]}""").forEach {
            assertThat(call(HttpMethod.PUT, owner, it, "/$id/vote").first).describedAs(it).isEqualTo(400)
        }
    }

    @Test
    fun disappearsWithTheRoom() {
        open(owner)
        val id = poll(owner)!!["id"].asString()
        vote(owner, id, 0)

        manageRoomUseCase.delete(room.id, owner)

        assertThat(jdbcClient.sql("select count(*) from polls where room_id = ?").param(room.id).query(Int::class.java).single()).isZero()
        assertThat(storedVotes(id)).isZero()
    }

    private fun storedVotes(pollId: String) = jdbcClient.sql("select count(*) from poll_votes where poll_id = ?").param(UUID.fromString(pollId)).query(Int::class.java).single()

    private fun messages() = readMessagesUseCase.list(ListMessagesQuery(room.id, owner, MessageCursor.Before(null), 50)).messages.map { it.message.text }

    private fun poll(member: UUID): JsonNode? = call(HttpMethod.GET, member).let { (status, body) ->
        assertThat(status).isEqualTo(200)
        jsonMapper.readTree(body)["poll"]
    }

    private fun votes(): List<Set<UUID>> = poll(owner)!!["options"].toList().map { option -> option["memberIds"].toList().map { UUID.fromString(it.asString()) }.toSet() }

    private fun open(member: UUID) = call(HttpMethod.POST, member, """{"question":"어디서 볼까","options":["강남","홍대"]}""").first

    private fun vote(member: UUID, pollId: String, vararg choices: Int) = call(HttpMethod.PUT, member, """{"choices":${choices.toList()}}""", "/$pollId/vote").first

    private fun close(member: UUID, pollId: String) = call(HttpMethod.DELETE, member, path = "/$pollId").first

    private fun call(method: HttpMethod, member: UUID, json: String? = null, path: String = ""): Pair<Int, ByteArray> = mockMvc.request(method, "/api/rooms/${room.id}/poll$path") {
        with(authentication(UsernamePasswordAuthenticationToken.authenticated(member, null, emptyList())))
        json?.let {
            contentType = MediaType.APPLICATION_JSON
            content = it
        }
    }.andReturn().response.let { it.status to it.contentAsByteArray }
}
