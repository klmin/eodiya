package com.klmin.eodiya

import com.klmin.eodiya.common.security.InternalApiKey
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

/** location 이 기대는 약속: 지금 방에 누가 있는지, 그리고 대신 말하기. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class InternalApiTests {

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

    @Test
    fun tellsWhoIsInTheRoomNow() {
        val owner = testMembers.signUp()
        val friend = testMembers.signUp()
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        assertThat(presence(room.id)["participants"].toList().map { it["memberId"].asString() }).containsExactly("$owner")

        val joinedAt = joinRoomUseCase.join(room.inviteCode.value, friend).room.participants.last().joinedAt
        say(room.id, friend, "도착").andExpect { status { isNoContent() } }

        val presence = presence(room.id)
        assertThat(presence["participants"].last()["memberId"].asString()).isEqualTo("$friend")
        // 두 번 물어도 같은 값이어야 한다. 이것으로 같은 참여인지 가린다
        assertThat(presence(room.id)).isEqualTo(presence)
        assertThat(presence["participants"].last()["joinedAt"].asString()).startsWith("$joinedAt".substringBefore("."))
        assertThat(presence["roomName"].asString()).isNotEmpty()
        assertThat(presence["ownerId"].asString()).isEqualTo("$owner")
        assertThat(presence["latestMessageSeq"].asLong()).isEqualTo(1)
        assertThat(presence["deletedMessageCount"].asLong()).isZero()
        assertThat(presence["reactionChangeCount"].asLong()).isZero()
        assertThat(presence(UUID.randomUUID())["participants"]).isEmpty()
    }

    @Test
    fun outsidersCannotSpeakInTheRoom() {
        val room = openRoomUseCase.open(OpenRoomCommand(testMembers.signUp(), "가족")).room

        say(room.id, testMembers.signUp(), "도착").andExpect { status { isNotFound() } }
    }

    @Test
    fun opensOnlyWithTheKey() {
        val path = "/internal/rooms/${UUID.randomUUID()}/presence"

        mockMvc.get(path).andExpect { status { isUnauthorized() } }
        mockMvc.get(path) { header(InternalApiKey.HEADER, "wrong") }.andExpect { status { isUnauthorized() } }
        // 로그인한 사용자도 부를 수 없다
        mockMvc.get(path) { with(user("member")) }.andExpect { status { isForbidden() } }
    }

    private fun presence(roomId: UUID) = jsonMapper.readTree(
        mockMvc.get("/internal/rooms/$roomId/presence") { header(InternalApiKey.HEADER, KEY) }.andExpect { status { isOk() } }.andReturn().response.contentAsString,
    )

    private fun say(roomId: UUID, senderId: UUID, text: String) = mockMvc.post("/internal/rooms/$roomId/messages") {
        header(InternalApiKey.HEADER, KEY)
        contentType = MediaType.APPLICATION_JSON
        content = """{"senderId":"$senderId","text":"$text"}"""
    }

    private companion object {
        const val KEY = "local-only"
    }
}
