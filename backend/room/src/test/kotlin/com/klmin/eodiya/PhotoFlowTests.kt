package com.klmin.eodiya

import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.chat.application.port.`in`.DeleteMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.DiscardPhotosUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.chat.application.port.out.PhotoStorePort
import com.klmin.eodiya.chat.application.port.out.PhotoTrashPort
import com.klmin.eodiya.chat.domain.Photo
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ManageRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.domain.Room
import com.klmin.eodiya.testing.WalEvents
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration
import java.util.UUID

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class PhotoFlowTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    @Autowired
    private lateinit var clock: Clock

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
    private lateinit var discardPhotosUseCase: DiscardPhotosUseCase

    @Autowired
    private lateinit var photoStorePort: PhotoStorePort

    @Autowired
    private lateinit var photoTrashPort: PhotoTrashPort

    private val owner by lazy { testMembers.signUp("방장") }
    private val friend by lazy { testMembers.signUp("친구") }
    private val room: Room by lazy { openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room.also { joinRoomUseCase.join(it.inviteCode.value, friend) } }

    @Test
    fun sendsThePictureWithoutWhereItWasTaken() {
        WalEvents(jdbcClient, "photo_flow_tests").use { wal ->
            val sent = send(owner, testPhoto(40, 30, secret = "GPS 37.4979"))

            assertThat(sent.status).isEqualTo(201)
            val message = jsonMapper.readTree(sent.contentAsByteArray)
            assertThat(message["photo"].asBoolean() to message["text"].asString()).isEqualTo(true to "📷 사진")
            assertThat(wal.take("message-sent.v1").single { it["roomId"].asString() == room.id.toString() }["preview"].asString()).isEqualTo("📷 사진")
        }
        val seen = view(friend, 1)
        assertThat(seen.status to seen.contentType).isEqualTo(200 to MediaType.IMAGE_JPEG_VALUE)
        assertThat(seen.getHeader("Cache-Control")).contains("no-store")
        assertThat(String(seen.contentAsByteArray, Charsets.ISO_8859_1)).doesNotContain("Exif", "37.4979")
        assertThat(trashed(photoIds().single())).isFalse()
    }

    @Test
    fun isSeenOnlyByWhoSeesTheMessage() {
        send(friend)
        val newcomer = testMembers.signUp()
        joinRoomUseCase.join(room.inviteCode.value, newcomer)
        assertThat(listOf(owner, friend).map { view(it, 1).status }).containsOnly(200)
        // 들어오기 전의 것, 방 밖, 없는 것
        assertThat(view(newcomer, 1).status).isEqualTo(404)
        assertThat(view(testMembers.signUp(), 1).status).isEqualTo(404)
        listOf(Long.MIN_VALUE, -1, 0, 9, Long.MAX_VALUE).forEach { assertThat(view(owner, it).status).isEqualTo(404) }

        manageBlocksUseCase.block(Block(owner, friend))
        assertThat(view(owner, 1).status).isEqualTo(404)
        manageBlocksUseCase.unblock(Block(owner, friend))
        assertThat(view(owner, 1).status).isEqualTo(200)

        leaveRoomUseCase.leave(room.id, friend)
        assertThat(view(friend, 1).status).isEqualTo(404)
    }

    @Test
    fun gathersOnlyThePhotosOneCanSee() {
        send(owner)
        val newcomer = testMembers.signUp()
        joinRoomUseCase.join(room.inviteCode.value, newcomer)
        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "글"))
        send(friend)
        send(owner)
        assertThat(photos(owner)).containsExactly(1, 3, 4)
        assertThat(photos(newcomer)).containsExactly(3, 4)
        assertThat(photos(owner, before = 4)).containsExactly(1, 3)

        deleteMessageUseCase.delete(room.id, 4, owner)
        manageBlocksUseCase.block(Block(owner, friend))
        assertThat(photos(owner)).containsExactly(1)
        assertThat(list(testMembers.signUp()).status).isEqualTo(404)
    }

    @Test
    fun gathersPhotosPageByPage() {
        repeat(13) { send(owner) }
        val first = jsonMapper.readTree(list(owner).contentAsByteArray)
        assertThat(first["messages"].size() to first["nextCursor"].asLong()).isEqualTo(12 to 2L)
        assertThat(photos(owner, before = 2)).containsExactly(1)
    }

    @Test
    fun rejectsOutsidersAndBadFiles() {
        assertThat(send(testMembers.signUp()).status).isEqualTo(404)
        assertThat(send(owner, "사진이 아님".toByteArray()).status).isEqualTo(400)
        assertThat(send(owner, ByteArray(Photo.MAX_BYTES + 1)).status).isEqualTo(400)
        assertThat(send(owner, type = MediaType.IMAGE_PNG).status).isEqualTo(415)
        assertThat(photoIds()).isEmpty()
    }

    @Test
    fun deletingTheMessageDeletesTheFile() {
        repeat(2) { send(owner) }
        val (deleted, kept) = photoIds()

        deleteMessageUseCase.delete(room.id, 1, owner)
        assertThat(view(friend, 1).status).isEqualTo(404)
        discardAll()

        assertThat(photoStorePort.load(deleted)).isNull()
        assertThat(photoStorePort.load(kept)).isNotNull()
    }

    @Test
    fun sendingAgainWithTheSameRequestIdKeepsOnePhoto() {
        val requestId = UUID.randomUUID()
        val seqs = List(2) { jsonMapper.readTree(send(owner, requestId = requestId).contentAsByteArray)["seq"].asLong() }

        assertThat(seqs).containsExactly(1, 1)
        assertThat(view(friend, 1).status).isEqualTo(200)
        // 다시 올린 것은 지울 목록에 남는다
        assertThat(trashed(photoIds().single())).isFalse()
    }

    @Test
    fun closingTheRoomDeletesItsFiles() {
        repeat(2) { send(owner) }
        val photoIds = photoIds()

        manageRoomUseCase.delete(room.id, owner)
        discardAll()

        assertThat(photoIds.map(photoStorePort::load)).containsOnlyNulls()
    }

    // 올린 뒤 메시지를 저장하지 못하고 멈춘 것
    @Test
    fun abandonedUploadsAreDeletedLater() {
        val abandoned = UUID.randomUUID()
        val uploading = UUID.randomUUID()
        listOf(abandoned to Duration.ofSeconds(-1), uploading to Duration.ofMinutes(5)).forEach { (id, left) ->
            photoTrashPort.put(id, clock.instant() + left)
            photoStorePort.save(id, Photo.clean(testPhoto(10, 10)))
        }

        discardAll()

        assertThat(photoStorePort.load(abandoned)).isNull()
        assertThat(photoStorePort.load(uploading)).isNotNull()
        assertThat(trashed(abandoned) to trashed(uploading)).isEqualTo(false to true)
    }

    /** 스케줄러가 잡고 있는 것은 건너뛰므로, 그것까지 끝날 때를 기다린다. */
    private fun discardAll() {
        val deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        do {
            while (discardPhotosUseCase.discardNext()) Thread.onSpinWait()
            val left = jdbcClient.sql("select count(*) from photo_trash where delete_after <= now()").query(Int::class.java).single()
        } while (left > 0 && System.nanoTime() < deadline)
    }

    private fun photoIds(): List<UUID> = jdbcClient.sql("select photo_id from chat_messages where room_id = ? and photo_id is not null order by seq").param(room.id).query { rs, _ -> rs.getObject(1, UUID::class.java) }.list()

    private fun trashed(photoId: UUID) = jdbcClient.sql("select count(*) from photo_trash where photo_id = ?").param(photoId).query(Int::class.java).single() > 0

    private fun send(member: UUID, file: ByteArray = testPhoto(10, 10), type: MediaType = MediaType.IMAGE_JPEG, requestId: UUID? = null): MockHttpServletResponse = mockMvc.post("/api/rooms/${room.id}/photos") {
        requestId?.let { param("requestId", "$it") }
        with(login(member))
        contentType = type
        content = file
    }.andReturn().response

    private fun list(member: UUID, before: Long? = null): MockHttpServletResponse = mockMvc.get("/api/rooms/${room.id}/photos") {
        before?.let { param("before", "$it") }
        with(login(member))
    }.andReturn().response

    private fun photos(member: UUID, before: Long? = null): List<Long> = jsonMapper.readTree(list(member, before).contentAsByteArray)["messages"].toList().map { it["seq"].asLong() }

    // <img> 가 보내는 Accept
    private fun view(member: UUID, seq: Long): MockHttpServletResponse = mockMvc.get("/api/rooms/${room.id}/messages/$seq/photo") {
        with(login(member))
        header("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
    }.andReturn().response

    private fun login(memberId: UUID) = authentication(UsernamePasswordAuthenticationToken.authenticated(memberId, null, emptyList()))
}
