package com.klmin.eodiya

import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.poll.application.port.`in`.PollUseCase
import com.klmin.eodiya.room.application.port.`in`.GetPresenceUseCase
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
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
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
    private lateinit var pollUseCase: PollUseCase

    @Autowired
    private lateinit var getPresenceUseCase: GetPresenceUseCase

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

        assertThat(poll(owner)!!["closed"].asBoolean()).isTrue()
        assertThat(votes()).containsExactly(emptySet(), setOf(owner, friend))
        assertThat(messages().drop(1)).containsExactly("🗳️ 투표를 마쳤어요: 어디서 볼까\n· 홍대 2명\n· 강남 0명")
        assertThat(vote(friend, id, 0)).isEqualTo(409)

        // 새로 열면 결과는 지워지고, 앞의 것과 섞이지 않는다
        assertThat(open(friend)).isEqualTo(204)
        assertThat(poll(owner)!!["closed"].asBoolean()).isFalse()
        assertThat(storedVotes(id)).isZero()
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

    // 스케줄러가 뒤에서 같이 돌 수 있어, 누가 마쳤는지가 아니라 한 번만 마쳤는지를 본다
    @Test
    fun closesItselfAtTheDeadline() {
        openUntilJustNow(friend)
        val id = UUID.fromString(poll(owner)!!["id"].asString())
        assertThat(vote(owner, "$id", 0)).isEqualTo(409)
        val readBefore = readSeq(friend)
        Executors.newFixedThreadPool(4).use { pool -> pool.invokeAll(List(4) { Callable { closeAllDue() } }).forEach { it.get() } }

        assertThat(poll(owner)!!["closed"].asBoolean()).isTrue()
        val result = lastMessage()
        assertThat(messages()).hasSize(2)
        assertThat(result.message.text).isEqualTo("🗳️ 투표가 마감됐어요: 어디서 볼까\n· 강남 0명\n· 홍대 0명")
        assertThat(result.message.senderId).isEqualTo(friend)
        // 연 사람이 지금 한 말이 아니라, 그 사람에게도 안 읽은 메시지다
        assertThat(readSeq(friend)).isEqualTo(readBefore)

        // 연 사람이 나갔으면 방장이 말한다
        openUntilJustNow(friend)
        leaveRoomUseCase.leave(room.id, friend)
        closeAllDue()
        assertThat(lastMessage().message.senderId).isEqualTo(owner)
    }

    @Test
    fun forgetsTheResultAfterADay() {
        open(owner)
        val id = poll(owner)!!["id"].asString()
        vote(owner, id, 0)
        close(owner, id)
        pollUseCase.forgetOver()
        assertThat(storedVotes(id)).isOne()

        jdbcClient.sql("update polls set closed_at = now() - interval '1 day' where room_id = ?").param(room.id).update()
        assertThat(poll(owner)).isNull()
        pollUseCase.forgetOver()
        assertThat(storedVotes(id)).isZero()
    }

    @Test
    fun staysOpenUntilTheDeadline() {
        val closesAt = Instant.now().plus(Duration.ofHours(1)).truncatedTo(ChronoUnit.SECONDS)
        assertThat(open(owner, Instant.EPOCH)).isEqualTo(400)
        assertThat(open(owner, closesAt)).isEqualTo(204)
        closeAllDue()

        val poll = poll(friend)!!
        assertThat(Instant.parse(poll["closesAt"].asString())).isEqualTo(closesAt)
        assertThat(vote(friend, poll["id"].asString(), 0)).isEqualTo(204)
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

    private fun open(member: UUID, closesAt: Instant? = null) = call(HttpMethod.POST, member, """{"question":"어디서 볼까","options":["강남","홍대"],"closesAt":${closesAt?.let { "\"$it\"" }}}""").first

    /** 열고 나서 시간이 흐른 것처럼 마감을 당긴다. */
    private fun openUntilJustNow(member: UUID) {
        assertThat(open(member, Instant.now().plusSeconds(3600))).isEqualTo(204)
        jdbcClient.sql("update polls set closes_at = now() - interval '1 second' where room_id = ?").param(room.id).update()
    }

    private fun closeAllDue() {
        do {
            val more = pollUseCase.closeNextDue()
        } while (more)
    }

    private fun readSeq(member: UUID) = getPresenceUseCase.getPresence(room.id).reads.single { it.memberId == member }.upTo

    private fun lastMessage() = readMessagesUseCase.list(ListMessagesQuery(room.id, owner, MessageCursor.Before(null), 1)).messages.single()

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
