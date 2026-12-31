package com.klmin.eodiya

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
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** 보안 필터, 컨트롤러, 서비스, DB 를 모두 이어서 권한과 흐름을 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class ApiFlowTests {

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
    private lateinit var getRoomUseCase: GetRoomUseCase

    @Test
    fun outsidersCannotSeeOrTouchTheRoom() {
        val owner = member()
        val outsider = member()
        val room = openRoom(owner)
        val id = room["id"].asString()

        mockMvc.get("/api/rooms/$id") { with(login(outsider)) }.andExpect { status { isNotFound() } }
        mockMvc.delete("/api/rooms/$id") {
            with(login(outsider))
        }.andExpect { status { isNotFound() } }
        mockMvc.delete("/api/rooms/$id/participants/me") {
            with(login(outsider))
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
        }.andExpect {
            status { isOk() }
            jsonPath("$.participants[1].nickname") { value("친구") }
        }
        mockMvc.delete("/api/rooms/$id") {
            with(login(friend))
        }.andExpect { status { isForbidden() } }
        mockMvc.delete("/api/rooms/$id/participants/me") {
            with(login(friend))
        }.andExpect { status { isNoContent() } }
        mockMvc.get("/api/rooms/$id") { with(login(friend)) }.andExpect { status { isNotFound() } }

        mockMvc.delete("/api/rooms/$id") {
            with(login(owner))
        }.andExpect { status { isNoContent() } }
        mockMvc.get("/api/invitations/$code") { with(login(friend)) }.andExpect { status { isNotFound() } }
        mockMvc.post("/api/invitations/$code/participants") {
            with(login(friend))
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
        }

        remove(other, friend).andExpect { status { isForbidden() } }
        remove(owner, member()).andExpect { status { isNotFound() } }
        remove(owner, owner).andExpect { status { isBadRequest() } }
        val removed = body(remove(friend, owner).andExpect { status { isOk() } }.andReturn().response.contentAsByteArray)

        assertThat(removed["participants"].toList().map { it["memberId"].asString() }).containsExactly("$owner", "$other")
        mockMvc.get("/api/rooms/${room.id}") { with(login(friend)) }.andExpect { status { isNotFound() } }
        mockMvc.post("/api/invitations/$code/participants") {
            with(login(friend))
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

    // 읽는 사이에 대화가 오간 방은 앞으로 올라가고, 남은 방은 빠지거나 겹치지 않는다
    @Test
    fun roomsWithRecentMessagesComeFirst() {
        val owner = member()
        val rooms = List(4) { openRoom(owner)["id"].asString() }
        fun talk(roomId: String) = mockMvc.post("/api/rooms/$roomId/messages") {
            with(login(owner))
            json("""{"text":"안녕"}""")
        }.andExpect { status { isCreated() } }
        fun list(query: String) = body(mockMvc.get("/api/rooms?$query") { with(login(owner)) }.andReturn().response.contentAsByteArray)
        fun ids(page: JsonNode) = page["rooms"].toList().map { it["id"].asString() }

        talk(rooms[1])
        val first = list("size=2")
        assertThat(ids(first)).containsExactly(rooms[1], rooms[3])
        assertThat(Instant.parse(first["rooms"][0]["lastActiveAt"].asString())).isAfter(Instant.parse(first["rooms"][1]["lastActiveAt"].asString()))

        talk(rooms[3])
        assertThat(ids(list("size=2&cursor=${first["nextCursor"].asString()}"))).containsExactly(rooms[2], rooms[0])
        assertThat(ids(list("size=4"))).containsExactly(rooms[3], rooms[1], rooms[2], rooms[0])

        listOf("x", rooms[0], "1_x", "99999999999999999999_${rooms[0]}").forEach { cursor ->
            mockMvc.get("/api/rooms?cursor=$cursor") { with(login(owner)) }.andExpect { status { isBadRequest() } }
        }
    }

    @Test
    fun renamesTheRoomForEveryone() {
        val owner = member()
        val friend = member()
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "귀가")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)
        fun rename(requester: UUID, json: String) = mockMvc.patch("/api/rooms/${room.id}") {
            with(login(requester))
            json(json)
        }

        rename(friend, """{"name":"가족"}""").andExpect { status { isForbidden() } }
        rename(member(), """{"name":"가족"}""").andExpect { status { isNotFound() } }
        listOf("{}", """{"name":" "}""", """{"name":"${"가".repeat(51)}"}""").forEach { rename(owner, it).andExpect { status { isBadRequest() } } }
        rename(owner, """{"name":" 가족 "}""").andExpect {
            status { isOk() }
            jsonPath("$.name") { value("가족") }
        }
        mockMvc.get("/api/rooms/${room.id}") { with(login(friend)) }.andExpect { jsonPath("$.name") { value("가족") } }
    }

    // 끈 것은 나에게만 보이고, 읽은 곳과 섞이지 않는다
    @Test
    fun handsOverTheRoom() {
        val owner = member()
        val friend = member()
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "귀가")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)
        fun handOver(requester: UUID, target: UUID?) = mockMvc.put("/api/rooms/${room.id}/owner") {
            with(login(requester))
            json(target?.let { """{"memberId":"$it"}""" } ?: "{}")
        }

        handOver(friend, friend).andExpect { status { isForbidden() } }
        handOver(member(), friend).andExpect { status { isNotFound() } }
        handOver(owner, member()).andExpect { status { isBadRequest() } }
        handOver(owner, null).andExpect { status { isBadRequest() } }

        handOver(owner, friend).andExpect {
            status { isOk() }
            jsonPath("$.ownerId") { value("$friend") }
        }
        handOver(owner, owner).andExpect { status { isForbidden() } }
        handOver(friend, owner).andExpect { status { isOk() } }
    }

    @Test
    fun mutingIsPersonal() {
        val owner = member()
        val friend = member()
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "귀가")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)
        fun mute(requester: UUID, json: String) = mockMvc.put("/api/rooms/${room.id}/notifications") {
            with(login(requester))
            json(json)
        }

        mute(friend, """{"muted":true}""").andExpect { status { isNoContent() } }
        mute(friend, "{}").andExpect { status { isBadRequest() } }
        mute(member(), """{"muted":true}""").andExpect { status { isNotFound() } }

        listOf(friend to true, owner to false).forEach { (viewer, muted) ->
            mockMvc.get("/api/rooms/${room.id}") { with(login(viewer)) }.andExpect { jsonPath("$.muted") { value(muted) } }
            mockMvc.get("/api/rooms") { with(login(viewer)) }.andExpect { jsonPath("$.rooms[0].muted") { value(muted) } }
        }
        // 방의 다른 것이 바뀌어도 그대로다
        joinRoomUseCase.join(room.inviteCode.value, member())
        assertThat(getRoomUseCase.getRoom(room.id, friend).muted).isTrue()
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
        contentType = MediaType.APPLICATION_JSON
        content = body
    }
}
