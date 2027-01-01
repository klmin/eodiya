package com.klmin.eodiya

import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.chat.application.port.`in`.DeleteMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendPhotoCommand
import com.klmin.eodiya.chat.application.port.`in`.SendPhotoUseCase
import com.klmin.eodiya.common.security.Identity
import com.klmin.eodiya.report.application.port.`in`.DeliverReportsUseCase
import com.klmin.eodiya.report.application.port.`in`.HandleReportsUseCase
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
import org.springframework.core.env.Environment
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.request
import org.springframework.web.client.RestClient
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class ReportFlowTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    @Autowired
    private lateinit var environment: Environment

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
    private lateinit var sendPhotoUseCase: SendPhotoUseCase

    @Autowired
    private lateinit var deleteMessageUseCase: DeleteMessageUseCase

    @Autowired
    private lateinit var deliverReportsUseCase: DeliverReportsUseCase

    @Autowired
    private lateinit var handleReportsUseCase: HandleReportsUseCase

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    private val owner by lazy { testMembers.signUp("방장") }
    private val friend by lazy { testMembers.signUp("친구") }
    private val room: Room by lazy { openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room.also { joinRoomUseCase.join(it.inviteCode.value, friend) } }

    @Test
    fun mailsWhatWasSaidEvenIfItIsDeletedAfterwards() {
        send(friend, "나쁜 말")
        assertThat(report(owner, "messages/1", "ABUSE", "자꾸 그래요").status).isEqualTo(204)
        deleteMessageUseCase.delete(room.id, 1, friend)

        val mail = deliver().single()
        assertThat(mail["Subject"].asString()).isEqualTo("[어디야] 신고: 욕설·괴롭힘")
        assertThat(mail["To"].single()["Address"].asString()).isEqualTo("help@klmin.dev")
        assertThat(mail["Text"].asString()).contains("나쁜 말", "자꾸 그래요", "방장 ($owner)", "친구 ($friend)")
        assertThat(waiting()).isZero()
    }

    @Test
    fun mailsThePhoto() {
        sendPhotoUseCase.sendPhoto(SendPhotoCommand(room.id, friend, testPhoto(40, 30)))
        assertThat(report(owner, "messages/1", "SEXUAL").status).isEqualTo(204)

        val attachment = deliver().single()["Attachments"].single()
        assertThat(attachment["ContentType"].asString()).isEqualTo("image/jpeg")
        assertThat(attachment["Size"].asInt()).isPositive()
    }

    @Test
    fun reportsWhoIsInTheRoomOrWhoLeftAMessage() {
        send(friend, "나쁜 말")
        assertThat(report(owner, "participants/$friend", "STALKING").status).isEqualTo(204)
        assertThat(deliver().single()["Text"].asString()).contains("스토킹·협박", "친구 ($friend)").doesNotContain("나쁜 말")

        leaveRoomUseCase.leave(room.id, friend)
        assertThat(report(owner, "participants/$friend", "STALKING").status).isEqualTo(400)
        assertThat(report(owner, "messages/1", "ABUSE").status).isEqualTo(204)
    }

    @Test
    fun rejectsWhatTheReporterCannotSee() {
        send(friend, "들어오기 전")
        val newcomer = testMembers.signUp()
        listOf("messages/1", "participants/$friend").forEach { assertThat(report(newcomer, it, "ABUSE").status).isEqualTo(404) }
        joinRoomUseCase.join(room.inviteCode.value, newcomer)
        assertThat(report(newcomer, "messages/1", "ABUSE").status).isEqualTo(404)
        assertThat(report(owner, "messages/99", "ABUSE").status).isEqualTo(404)

        assertThat(report(friend, "messages/1", "ABUSE").status).isEqualTo(400)
        listOf("OTHER", "없는 이유", "").forEach { assertThat(report(owner, "messages/1", it).status).isEqualTo(400) }
        assertThat(report(owner, "messages/1", "ABUSE", "가".repeat(501)).status).isEqualTo(400)
        manageBlocksUseCase.block(Block(owner, friend))
        assertThat(report(owner, "messages/1", "ABUSE").status).isEqualTo(404)
        // 메시지를 가렸어도 사람은 신고할 수 있다
        assertThat(waiting()).isZero()
        assertThat(report(owner, "participants/$friend", "ABUSE").status).isEqualTo(204)
    }

    @Test
    fun letsOnlyTheOperatorHandleReports() {
        sendPhotoUseCase.sendPhoto(SendPhotoCommand(room.id, friend, testPhoto(40, 30)))
        send(friend, "나쁜 말")
        assertThat(report(owner, "messages/1", "SEXUAL").status).isEqualTo(204)
        assertThat(report(owner, "messages/2", "ABUSE", "자꾸 그래요").status).isEqualTo(204)
        assertThat(report(owner, "participants/$friend", "STALKING").status).isEqualTo(204)
        assertThat(operate(HttpMethod.GET, "", operator = false).status).isEqualTo(403)

        val (photo, text, person) = listed()
        assertThat(photo["message"]["photo"].asBoolean()).isTrue()
        assertThat(operate(HttpMethod.GET, "/${photo["id"].asString()}/photo").contentAsByteArray).isNotEmpty()
        assertThat(listOf(text["message"]["text"], text["detail"], text["reportedNickname"], text["reporterNickname"]).map { it.asString() }).containsExactly("나쁜 말", "자꾸 그래요", "친구", "방장")
        assertThat(person.has("message")).isFalse()

        // 처리를 마쳐야 사라진다. 메시지를 지우는 것은 몇 번 해도 같다
        val path = "/${text["id"].asString()}"
        repeat(2) { assertThat(operate(HttpMethod.DELETE, "$path/message").status).isEqualTo(204) }
        assertThat(jdbcClient.sql("select deleted from chat_messages where room_id = ? and seq = 2").param(room.id).query(Boolean::class.java).single()).isTrue()
        assertThat(listed()).hasSize(3)
        assertThat(operate(HttpMethod.DELETE, "/${person["id"].asString()}/message").status).isEqualTo(404)
        repeat(2) { assertThat(operate(HttpMethod.DELETE, path).status).isEqualTo(204) }
        assertThat(listed()).hasSize(2)
        assertThat(operate(HttpMethod.DELETE, "$path/message").status).isEqualTo(404)
    }

    @Test
    fun forgetsOldReportsOnlyAfterTheyWereMailed() {
        assertThat(report(owner, "participants/$friend", "SPAM").status).isEqualTo(204)
        handleReportsUseCase.forgetOld()
        assertThat(listed()).hasSize(1)
        deliver()
        jdbcClient.sql("update reports set mailed_at = now() - interval '31 days' where room_id = ?").param(room.id).update()
        handleReportsUseCase.forgetOld()
        assertThat(listed()).isEmpty()
    }

    private fun operate(method: HttpMethod, path: String, operator: Boolean = true) = mockMvc.request(method, "/api/operator/reports$path") {
        with(authentication(Identity(owner, "login", operator)))
    }.andReturn().response

    /** 다른 테스트의 신고도 쌓여 있어, 내가 신고한 사람의 것만 끝까지 읽어 고른다. */
    private fun listed(): List<JsonNode> {
        val pages = generateSequence(jsonMapper.readTree(operate(HttpMethod.GET, "").contentAsByteArray)) { page ->
            page["nextCursor"]?.takeUnless { it.isNull }?.let { jsonMapper.readTree(operate(HttpMethod.GET, "?cursor=${it.asString()}").contentAsByteArray) }
        }
        return pages.flatMap { it["reports"].toList() }.filter { it["reportedId"].asString() == "$friend" }.toList()
    }

    private fun send(sender: UUID, text: String) = sendMessageUseCase.send(SendMessageCommand(room.id, sender, text))

    private fun report(member: UUID, target: String, reason: String, detail: String? = null) = mockMvc.post("/api/rooms/${room.id}/$target/report") {
        with(authentication(UsernamePasswordAuthenticationToken.authenticated(member, null, emptyList())))
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = jsonMapper.writeValueAsString(mapOf("reason" to reason, "detail" to detail))
    }.andReturn().response

    /** 스케줄러가 먼저 잡았을 수 있어, 내 방의 신고가 다 나갈 때까지 기다린다. */
    private fun deliver(): List<JsonNode> {
        val until = System.nanoTime() + 10_000_000_000
        while (deliverReportsUseCase.deliverNext() || waiting() > 0) check(System.nanoTime() < until) { "reports are still waiting" }
        val mailpit = RestClient.create(environment.getRequiredProperty("MAILPIT_URL"))
        fun read(path: String) = jsonMapper.readTree(mailpit.get().uri(path).retrieve().body(ByteArray::class.java))
        return read("/api/v1/search?query=${room.id}")["messages"].toList().map { read("/api/v1/message/${it["ID"].asString()}") }
    }

    private fun waiting() = jdbcClient.sql("select count(*) from reports where room_id = ? and mailed_at is null").param(room.id).query(Int::class.java).single()
}
