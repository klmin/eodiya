package com.klmin.eodiya

import com.klmin.eodiya.location.adapter.`in`.websocket.LiveRoomSocketHandler
import com.klmin.eodiya.location.application.port.out.LiveLocationPort
import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.LiveRoom
import com.klmin.eodiya.location.domain.Participant
import com.klmin.eodiya.location.domain.RoomState
import com.klmin.eodiya.location.domain.Sharing
import com.klmin.eodiya.testing.EventExamples
import com.klmin.eodiya.testing.FakeMemberService
import org.apache.kafka.clients.producer.ProducerRecord
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.kafka.core.KafkaTemplate
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CompletionStage
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** 실제 서버에 HTTP 와 WebSocket 으로 붙어 위치가 누구에게 나가는지 확인한다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
@ExtendWith(OutputCaptureExtension::class)
class LiveLocationFlowTests {

    @LocalServerPort
    private var port = 0

    @Autowired
    private lateinit var roomService: FakeRoomService

    @Autowired
    private lateinit var memberService: FakeMemberService

    @Autowired
    private lateinit var kafkaTemplate: KafkaTemplate<String, String>

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    @Autowired
    private lateinit var redis: StringRedisTemplate

    @Autowired
    private lateinit var liveLocationPort: LiveLocationPort

    @Autowired
    private lateinit var clock: Clock

    @Autowired
    private lateinit var liveRoomSocketHandler: LiveRoomSocketHandler

    private val http = HttpClient.newHttpClient()

    @AfterEach
    fun recoverCore() {
        roomService.failing = { false }
    }

    @Test
    fun onlyMutualSharersSeeEachOther() {
        val (owner, friend, roomId) = roomOfTwo()
        owner.startSharing(roomId)
        assertThat(owner.sendLocation(LAT).statusCode()).isEqualTo(204)

        assertThat(friend.locationOf(owner, roomId)).isNull()

        friend.startSharing(roomId)
        assertThat(friend.locationOf(owner, roomId)!!["latitude"].asDouble()).isEqualTo(LAT)

        friend.call("DELETE", "/api/rooms/$roomId/sharing")
        assertThat(friend.locationOf(owner, roomId)).isNull()
    }

    @Test
    fun sharingInOneRoomDoesNotLeakIntoAnother() {
        val (owner, friend, sharedRoom) = roomOfTwo()
        val otherRoom = owner.openRoom()
        friend.join(otherRoom)
        owner.startSharing(sharedRoom)
        friend.startSharing(sharedRoom)
        friend.startSharing(otherRoom)
        owner.sendLocation(LAT)

        assertThat(friend.locationOf(owner, sharedRoom)).isNotNull()
        assertThat(friend.locationOf(owner, otherRoom)).isNull()
    }

    @Test
    fun outsiderGetsNotFoundAndCannotShare() {
        val (_, _, roomId) = roomOfTwo()
        val outsider = user()

        assertThat(outsider.call("GET", "/api/rooms/$roomId/live").statusCode()).isEqualTo(404)
        assertThat(outsider.call("PUT", "/api/rooms/$roomId/sharing", SHARE).statusCode()).isEqualTo(404)
        assertThat(outsider.call("GET", "/api/me/sharings").body()).isEqualTo("""{"sharings":[]}""")
    }

    @Test
    fun turningOffOrLeavingDeletesTheStoredLocation() {
        val (owner, friend, roomId) = roomOfTwo()
        owner.startSharing(roomId)
        friend.startSharing(roomId)
        owner.sendLocation(LAT)
        friend.sendLocation(LAT)
        assertThat(owner.storedLocationTtl()).isBetween(1, 300)

        owner.call("DELETE", "/api/rooms/$roomId/sharing")
        friend.leave(roomId)

        listOf(owner, friend).forEach {
            await().until { it.storedLocationTtl() == NO_KEY }
            assertThat(it.sendLocation(LAT).statusCode()).isEqualTo(409)
            assertThat(it.storedLocationTtl()).isEqualTo(NO_KEY)
        }
    }

    @Test
    fun removedParticipantLosesLocationAndConnection() {
        val (_, friend, roomId) = roomOfTwo()
        friend.startSharing(roomId)
        friend.sendLocation(LAT)
        val socket = friend.connect(roomId)
        socket.await { it["sharing"].asBoolean() }

        friend.leave(roomId)

        assertThat(socket.closeCode()).isEqualTo(POLICY_VIOLATION)
        await().until { friend.storedLocationTtl() == NO_KEY }
        assertThat(friend.call("GET", "/api/rooms/$roomId/live").statusCode()).isEqualTo(404)
    }

    @Test
    fun deletingTheRoomTurnsEveryoneOff() {
        val (owner, friend, roomId) = roomOfTwo()
        friend.startSharing(roomId)
        friend.sendLocation(LAT)

        val joinedAt = friend.vanish(roomId)
        roomService.rooms.remove(UUID.fromString(roomId))
        friend.participantsLeft(roomId, joinedAt)

        await().until { friend.storedLocationTtl() == NO_KEY }
        assertThat(friend.call("GET", "/api/me/sharings").body()).isEqualTo("""{"sharings":[]}""")
    }

    // 끄기와 갱신이 어떤 순서로 겹쳐도 끈 뒤에 위치가 남지 않는다
    @Test
    fun turningOffWinsOverConcurrentUpdates() {
        val owner = user()
        val roomId = owner.openRoom()
        Executors.newFixedThreadPool(8).use { pool ->
            repeat(10) {
                owner.startSharing(roomId)
                val updates = (1..7).map { pool.submit { owner.sendLocation(LAT) } }
                val off = pool.submit { owner.call("DELETE", "/api/rooms/$roomId/sharing") }
                (updates + off).forEach { it.get(10, TimeUnit.SECONDS) }
                assertThat(owner.storedLocationTtl()).isEqualTo(NO_KEY)
            }
        }
    }

    // 번갈아 켜기만 하고 동시에 켠 적은 없는 두 사람. 읽는 사이에 바뀐 상태가 섞이면 위치가 새어 나간다
    @Test
    fun neverMixesStatesReadAtDifferentTimes() {
        val roomId = UUID.randomUUID()
        val now = Instant.now(clock)
        val members = List(20) { Participant(UUID.randomUUID(), now) }
        val (first, last) = members.first().memberId to members.last().memberId
        val done = AtomicBoolean()
        Executors.newSingleThreadExecutor().use { pool ->
            val leaks = pool.submit(
                Callable {
                    var leaked = 0
                    while (!done.get()) {
                        val view = LiveRoom(liveLocationPort.findParticipants(roomId, members), emptyList(), RoomState("방", 0, 0, null), now).viewedBy(last)!!
                        if (view.participants.first().location != null) leaked++
                    }
                    leaked
                },
            )
            repeat(1_000) {
                liveLocationPort.startSharing(Sharing(roomId, first, now, null), now)
                liveLocationPort.saveIfSharing(first, Coordinate(LAT, 127.0, 1.0), now)
                liveLocationPort.stopSharing(roomId, first, now)
                liveLocationPort.startSharing(Sharing(roomId, last, now, null), now)
                liveLocationPort.stopSharing(roomId, last, now)
            }
            done.set(true)
            assertThat(leaks.get(10, TimeUnit.SECONDS)).isZero()
        }
    }

    @Test
    fun storedLocationNeverOutlivesTheRemainingSharings() {
        val member = UUID.randomUUID()
        val now = Instant.now(clock)
        val soon = now + Duration.ofSeconds(10)
        val untilOff = Sharing(UUID.randomUUID(), member, now, null)
        val endsSoon = Sharing(UUID.randomUUID(), member, now, soon)
        fun ttl() = redis.getExpire("eodiya:location:$member")!!
        liveLocationPort.startSharing(untilOff, now)
        liveLocationPort.startSharing(endsSoon, now)
        liveLocationPort.saveIfSharing(member, Coordinate(LAT, 127.0, 1.0), now)
        assertThat(ttl()).isGreaterThan(200)

        // 늦게 끝나는 방을 끄면 남은 방이 끝나는 때까지만 둔다
        liveLocationPort.stopSharing(untilOff.roomId, member, now)
        assertThat(ttl()).isBetween(1, 10)

        // 켜 둔 방의 기간을 짧게 바꿔도 같다
        liveLocationPort.startSharing(untilOff, now)
        liveLocationPort.saveIfSharing(member, Coordinate(LAT, 127.0, 1.0), now)
        liveLocationPort.startSharing(untilOff.copy(expiresAt = soon), now)
        assertThat(ttl()).isBetween(1, 10)
    }

    @Test
    fun arrivingTellsTheRoomOnceAndTurnsSharingOff(output: CapturedOutput) {
        val (owner, friend, roomId) = roomOfTwo()
        val otherRoom = owner.openRoom()
        assertThat(owner.setDestination(roomId, LAT).statusCode()).isEqualTo(409)
        owner.startSharing(roomId)
        owner.startSharing(otherRoom)
        friend.startSharing(roomId)
        assertThat(owner.setDestination(roomId, LAT).statusCode()).isEqualTo(204)

        // 정한 사람에게만 보인다
        assertThat(owner.call("GET", "/api/me/sharings").body()).contains("destination", LAT.toString())
        owner.sendLocation(LAT + 0.1)
        listOf("/api/rooms/$roomId/live", "/api/me/sharings").forEach { assertThat(friend.call("GET", it).body()).doesNotContain(LAT.toString()) }
        assertThat(messages(roomId)).isEmpty()

        // 목적지에 켜 둔 다른 기기가 보낸 위치는 도착이 아니다
        assertThat(User(owner.id).sendLocation(LAT).statusCode()).isEqualTo(204)
        assertThat(messages(roomId)).isEmpty()

        // 거의 동시에 여러 번 보내도 한 번만 알린다
        Executors.newFixedThreadPool(4).use { pool ->
            (1..8).map { pool.submit { owner.sendLocation(LAT) } }.forEach { it.get(10, TimeUnit.SECONDS) }
        }
        assertThat(messages(roomId)).singleElement().asString().contains("도착", owner.id.toString())
        assertThat(friend.locationOf(owner, roomId)).isNull()
        assertThat(owner.sharedRooms()).containsExactly(otherRoom)
        assertThat(redis.hasKey("eodiya:destination:${owner.id}")).isFalse()
        assertThat(output.all).doesNotContain(LAT.toString())
    }

    @Test
    fun destinationDisappearsWithTheSharing() {
        val owner = user()
        val roomId = owner.openRoom()
        fun destinationTtl(room: String = roomId) = redis.execute(HTTL, listOf("eodiya:destination:${owner.id}"), room)
        owner.startSharing(roomId)
        owner.setDestination(roomId, LAT)
        assertThat(destinationTtl()).isBetween(3_500, 3_600)

        owner.call("DELETE", "/api/rooms/$roomId/sharing/destination")
        assertThat(destinationTtl()).isEqualTo(NO_KEY)
        owner.setDestination(roomId, LAT)
        owner.call("DELETE", "/api/rooms/$roomId/sharing")
        assertThat(destinationTtl()).isEqualTo(NO_KEY)

        // 끝나지 않는 다른 방이 있어도 이 방의 공유보다 오래 남지 않는다
        val untilOff = owner.openRoom()
        owner.call("PUT", "/api/rooms/$untilOff/sharing", """{"period":"UNTIL_OFF","timeZone":"Asia/Seoul"}""")
        owner.startSharing(roomId)
        owner.setDestination(roomId, LAT)
        owner.setDestination(untilOff, LAT)
        assertThat(destinationTtl()).isBetween(3_500, 3_600)
        assertThat(destinationTtl(untilOff)).isBetween(86_300, 86_400)
        listOf(roomId, untilOff).forEach { owner.call("DELETE", "/api/rooms/$it/sharing") }

        // 다시 켜면 목적지 없이 시작한다
        owner.startSharing(roomId)
        owner.sendLocation(LAT)
        assertThat(owner.sharedRooms()).containsExactly(roomId)
        assertThat(messages(roomId)).isEmpty()
    }

    @Test
    fun socketPushesOnlyWhatTheViewerMaySee() {
        val (owner, friend, roomId) = roomOfTwo()
        val socket = friend.connect(roomId)
        socket.await { !it["sharing"].asBoolean() }

        owner.startSharing(roomId)
        owner.sendLocation(LAT)
        val hidden = socket.await { it.participant(owner)["sharing"].asBoolean() }
        assertThat(hidden.participant(owner).location()).isNull()

        friend.startSharing(roomId)
        socket.await { it.participant(owner).location()?.get("latitude")?.asDouble() == LAT }

        owner.call("DELETE", "/api/rooms/$roomId/sharing")
        socket.await { !it.participant(owner)["sharing"].asBoolean() && it.participant(owner).location() == null }

        friend.leave(roomId)
        assertThat(socket.closeCode()).isEqualTo(POLICY_VIOLATION)
    }

    // 차단한 순간, 상대의 열린 화면에 있던 위치도 사라진다
    @Test
    fun blockingClearsTheLocationFromOpenScreens() {
        val (owner, friend, roomId) = roomOfTwo()
        listOf(owner, friend).forEach { it.startSharing(roomId) }
        owner.sendLocation(LAT)
        val socket = friend.connect(roomId)
        socket.await { it.participant(owner).location() != null }

        roomService.rooms.getValue(UUID.fromString(roomId)).blocks += owner.id to friend.id
        publish("eodiya.room", "visibility-changed.v1", EventExamples.visibilityChanged(UUID.fromString(roomId)))

        socket.await { it.participant(owner).location() == null }
        assertThat(owner.locationOf(friend, roomId)).isNull()
    }

    @Test
    fun socketSignalsNewMessagesWithoutTheirText() {
        val (owner, friend, roomId) = roomOfTwo()
        val socket = friend.connect(roomId)
        socket.await { it["latestMessageSeq"].asLong() == 0L }

        roomService.rooms.getValue(UUID.fromString(roomId)).messages += "어디야"
        publish("eodiya.chat", "message-sent.v1", EventExamples.messageSent(UUID.fromString(roomId), owner.id, listOf(friend.id), preview = "어디야"))

        val signal = socket.await { it["latestMessageSeq"].asLong() == 1L }
        assertThat(signal.toString()).doesNotContain("어디야")

        // 지우면 번호는 그대로이고 지운 수가 늘어난다
        roomService.rooms.getValue(UUID.fromString(roomId)).deletedMessageCount.incrementAndGet()
        publish("eodiya.chat", "message-deleted.v1", EventExamples.messageDeleted(UUID.fromString(roomId)))

        socket.await { it["deletedMessageCount"].asLong() == 1L && it["latestMessageSeq"].asLong() == 1L }
    }

    @Test
    fun renamingReachesOpenScreens() {
        val (_, friend, roomId) = roomOfTwo()
        val socket = friend.connect(roomId)
        socket.await { it["roomName"].asString() == "방" }

        roomService.rooms.getValue(UUID.fromString(roomId)).name = "가족"
        publish("eodiya.room", "room-renamed.v1", EventExamples.roomRenamed(UUID.fromString(roomId)))

        socket.await { it["roomName"].asString() == "가족" }
    }

    @Test
    fun readingReachesOpenScreensWithoutTellingWhoRead() {
        val (me, friend, roomId) = roomOfTwo()
        val socket = friend.connect(roomId)
        socket.await { it["reads"].isEmpty }

        val room = roomService.rooms.getValue(UUID.fromString(roomId))
        room.reads[me.id] = 1L..4L
        room.reads[friend.id] = 3L..5L
        publish("eodiya.chat", "messages-read.v1", EventExamples.messagesRead(UUID.fromString(roomId)))

        val reads = socket.await { !it["reads"].isEmpty }["reads"]
        assertThat(reads).isEqualTo(jsonMapper.readTree("""[{"after":0,"upTo":4}]"""))

        // 내가 읽음 표시를 끄면 남의 것도 사라진다
        room.receiptsOff += friend.id
        publish("eodiya.room", "visibility-changed.v1", EventExamples.visibilityChanged(UUID.fromString(roomId)))
        socket.await { it["reads"].isEmpty }
    }

    @Test
    fun reactingReachesOpenScreens() {
        val (_, friend, roomId) = roomOfTwo()
        val socket = friend.connect(roomId)
        socket.await { it["reactionChangeCount"].asLong() == 0L }

        roomService.rooms.getValue(UUID.fromString(roomId)).reactionChangeCount.incrementAndGet()
        publish("eodiya.chat", "reactions-changed.v1", EventExamples.reactionsChanged(UUID.fromString(roomId)))

        socket.await { it["reactionChangeCount"].asLong() == 1L }
    }

    @Test
    fun handingOverReachesOpenScreens() {
        val (_, friend, roomId) = roomOfTwo()
        val socket = friend.connect(roomId)
        socket.await { it["ownerId"].isNull }

        val newOwner = UUID.randomUUID()
        roomService.rooms.getValue(UUID.fromString(roomId)).ownerId = newOwner
        publish("eodiya.room", "room-owner-changed.v1", EventExamples.roomOwnerChanged(UUID.fromString(roomId)))

        socket.await { it["ownerId"].asString() == "$newOwner" }
    }

    @Test
    fun socketRejectsOutsidersOtherOriginsAndGuests() {
        val (owner, _, roomId) = roomOfTwo()

        assertThat(user().connect(roomId).closeCode()).isEqualTo(POLICY_VIOLATION)
        assertThatThrownBy { owner.connect(roomId, "https://evil.example") }.isInstanceOf(ExecutionException::class.java)
        assertThatThrownBy { owner.connect(roomId, token = "forged") }.isInstanceOf(ExecutionException::class.java)
    }

    @Test
    fun closesSocketsWhenTheirLoginEnds() {
        val (owner, friend, roomId) = roomOfTwo()
        val loggedOut = owner.connect(roomId)
        val otherDevice = User(owner.id).connect(roomId)
        val stillIn = friend.connect(roomId)
        listOf(loggedOut, otherDevice, stillIn).forEach { socket -> socket.await { true } }

        publish("eodiya.login", "login-ended.v1", EventExamples.loginEnded(owner.id, listOf(owner.loginId)))

        assertThat(loggedOut.closeCode()).isEqualTo(POLICY_VIOLATION)
        // 로그아웃하기 직전에 받은 신원으로 늦게 붙어도 받지 않는다
        assertThat(owner.connect(roomId).closeCode()).isEqualTo(POLICY_VIOLATION)
        liveRoomSocketHandler.heartbeat()
        listOf(otherDevice, stillIn).forEach { socket -> socket.await { true } }
    }

    // 나감 이벤트가 늦는 사이 다시 들어온 사람
    @Test
    fun comingBackStartsWithSharingOff() {
        val (owner, friend, roomId) = roomOfTwo()
        owner.startSharing(roomId)
        friend.startSharing(roomId)
        friend.sendLocation(LAT)
        assertThat(owner.locationOf(friend, roomId)).isNotNull()

        friend.join(roomId)

        assertThat(owner.locationOf(friend, roomId)).isNull()
        friend.startSharing(roomId)
        assertThat(owner.locationOf(friend, roomId)).isNotNull()
    }

    // 예전에 나간 이벤트가 이제야(또는 다시) 와도 새로 켠 것을 끄지 않는다
    @Test
    fun lateLeavingDoesNotTurnOffTheNewSharing() {
        val (owner, friend, roomId) = roomOfTwo()
        owner.startSharing(roomId)
        friend.startSharing(roomId)
        val first = friend.vanish(roomId)
        friend.join(roomId)
        friend.startSharing(roomId)
        friend.sendLocation(LAT)

        friend.participantsLeft(roomId, first)
        // 같은 토픽에서 순서대로 처리되므로, 뒤에 보낸 것이 끝나면 앞의 것도 끝났다
        val marker = user()
        val markerRoom = marker.openRoom()
        marker.startSharing(markerRoom)
        marker.participantsLeft(markerRoom, marker.vanish(markerRoom))
        await().until { marker.call("GET", "/api/me/sharings").body().contains("\"sharings\":[]") }

        assertThat(owner.locationOf(friend, roomId)).isNotNull()
    }

    // 나감 이벤트가 늦거나 빠졌는데 기기가 계속 보내는 경우
    @Test
    fun storesNothingForARoomThatWasLeft() {
        val (_, friend, roomId) = roomOfTwo()
        friend.startSharing(roomId)
        friend.setDestination(roomId, LAT)
        friend.vanish(roomId)

        assertThat(friend.sendLocation(LAT).statusCode()).isEqualTo(409)
        assertThat(friend.storedLocationTtl()).isEqualTo(NO_KEY)

        // 다시 들어와도 예전 목적지에 도착했다고 말하지 않는다
        friend.join(roomId)
        assertThat(friend.sendLocation(LAT).statusCode()).isEqualTo(409)
        assertThat(messages(roomId)).isEmpty()
    }

    @Test
    fun failingToConfirmLeavesSharingOff() {
        val (_, friend, roomId) = roomOfTwo()
        var asked = 0
        roomService.failing = { ++asked > 1 }

        assertThat(friend.call("PUT", "/api/rooms/$roomId/sharing", SHARE).statusCode()).isEqualTo(503)

        assertThat(asked).isGreaterThan(1)
        assertThat(friend.call("GET", "/api/me/sharings").body()).contains("\"sharings\":[]")
    }

    // 켜기를 확인하는 사이에 나갔다 들어와 새로 켠 경우
    @Test
    fun undoingAnOldStartKeepsTheNewSharing() {
        val (_, friend, roomId) = roomOfTwo()
        var asked = 0
        roomService.failing = {
            if (++asked == 2) {
                friend.vanish(roomId)
                friend.join(roomId)
                friend.startSharing(roomId)
            }
            false
        }

        assertThat(friend.call("PUT", "/api/rooms/$roomId/sharing", SHARE).statusCode()).isEqualTo(404)

        assertThat(friend.sharedRooms()).containsExactly(roomId)
    }

    // 누가 방에 있는지 모르면 아무 위치도 내보내지 않는다
    @Test
    fun showsNothingWhileTheRoomCannotBeAsked() {
        val (owner, friend, roomId) = roomOfTwo()
        listOf(owner, friend).forEach { it.startSharing(roomId) }
        owner.sendLocation(LAT)
        roomService.failing = { true }

        val response = friend.call("GET", "/api/rooms/$roomId/live")

        assertThat(response.statusCode()).isEqualTo(503)
        assertThat(response.body()).doesNotContain(LAT.toString())
        assertThat(friend.call("PUT", "/api/rooms/$roomId/sharing", SHARE).statusCode()).isEqualTo(503)
        // 끄는 것은 언제나 된다
        assertThat(friend.call("DELETE", "/api/rooms/$roomId/sharing").statusCode()).isEqualTo(204)
    }

    @Test
    fun coordinatesAreNotLogged(output: CapturedOutput) {
        val owner = user()
        owner.startSharing(owner.openRoom())
        owner.sendLocation(LAT)
        assertThat(owner.call("PUT", "/api/me/location", """{"latitude":123.98765,"longitude":1,"accuracy":1}""").statusCode()).isEqualTo(400)
        assertThat(owner.call("PUT", "/api/me/location", """{"latitude":"x98.7654","longitude":1,"accuracy":1}""").statusCode()).isEqualTo(400)
        assertThat(owner.call("PUT", "/api/me/location", """{"latitude":null}""").statusCode()).isEqualTo(400)

        assertThat(output.all).doesNotContain(LAT.toString(), "123.98765", "98.7654")
    }

    @Test
    fun rejectsUnknownPeriodAndTimeZone() {
        val owner = user()
        val roomId = owner.openRoom()
        listOf("""{"period":"FOREVER","timeZone":"Asia/Seoul"}""", """{"period":"TODAY","timeZone":"Mars/Base"}""", """{"timeZone":"UTC"}""").forEach {
            assertThat(owner.call("PUT", "/api/rooms/$roomId/sharing", it).statusCode()).isEqualTo(400)
        }
    }

    private fun roomOfTwo(): Triple<User, User, String> {
        val owner = user()
        val friend = user()
        val roomId = owner.openRoom()
        friend.join(roomId)
        return Triple(owner, friend, roomId)
    }

    private fun user() = User(UUID.randomUUID())

    private fun messages(roomId: String): List<String> = roomService.rooms.getValue(UUID.fromString(roomId)).messages

    private fun publish(topic: String, type: String, payload: String) {
        val record = ProducerRecord(topic, "key", payload)
        record.headers().add("eventType", type.toByteArray())
        kafkaTemplate.send(record).get()
    }

    private inner class User(val id: UUID, val loginId: String = UUID.randomUUID().toString()) {
        private val token = memberService.token(id, loginId)

        fun call(method: String, path: String, body: String? = null): HttpResponse<String> = http.send(
            HttpRequest.newBuilder(URI("http://localhost:$port$path"))
                .header("Authorization", "Bearer $token")
                .header("Content-Type", "application/json")
                .method(method, body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

        fun openRoom(): String = UUID.randomUUID().also { roomService.rooms[it] = FakeRoomService.Room() }.toString().also(::join)

        fun join(roomId: String) {
            roomService.rooms.getValue(UUID.fromString(roomId)).participants[id] = clock.instant()
        }

        /** 나갔지만 이벤트는 아직 오지 않았다. 끝난 참여가 언제 시작했는지 돌려준다. */
        fun vanish(roomId: String): Instant = checkNotNull(roomService.rooms.getValue(UUID.fromString(roomId)).participants.remove(id))

        fun participantsLeft(roomId: String, joinedAt: Instant) = publish("eodiya.room", "participants-left.v1", EventExamples.participantsLeft(UUID.fromString(roomId), id, joinedAt))

        fun leave(roomId: String) {
            val joinedAt = vanish(roomId)
            participantsLeft(roomId, joinedAt)
        }

        fun startSharing(roomId: String) = assertThat(call("PUT", "/api/rooms/$roomId/sharing", SHARE).statusCode()).isEqualTo(200)

        fun sendLocation(latitude: Double) = call("PUT", "/api/me/location", """{"latitude":$latitude,"longitude":127.0276,"accuracy":10}""")

        fun locationOf(other: User, roomId: String): JsonNode? = jsonMapper.readTree(call("GET", "/api/rooms/$roomId/live").body()).participant(other).location()

        fun setDestination(roomId: String, latitude: Double) = call("PUT", "/api/rooms/$roomId/sharing/destination", """{"latitude":$latitude,"longitude":127.0276}""")

        fun sharedRooms(): List<String> = jsonMapper.readTree(call("GET", "/api/me/sharings").body())["sharings"].toList().map { it["roomId"].asString() }

        fun storedLocationTtl(): Long = redis.getExpire("eodiya:location:$id")!!

        fun connect(roomId: String, origin: String = "http://localhost:$port", token: String = this.token): Socket {
            val socket = Socket()
            http.newWebSocketBuilder()
                .header("Authorization", "Bearer $token")
                .header("Origin", origin)
                .buildAsync(URI("ws://localhost:$port/api/ws/rooms/$roomId"), socket)
                .get(5, TimeUnit.SECONDS)
            return socket
        }
    }

    private inner class Socket : WebSocket.Listener {
        private val messages = LinkedBlockingQueue<JsonNode>()
        private val closed = LinkedBlockingQueue<Int>()
        private val partial = StringBuilder()

        override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
            partial.append(data)
            if (last) {
                messages.add(jsonMapper.readTree(partial.toString()))
                partial.clear()
            }
            webSocket.request(1)
            return null
        }

        override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
            closed.add(statusCode)
            return null
        }

        fun closeCode(): Int? = closed.poll(5, TimeUnit.SECONDS)

        fun await(condition: (JsonNode) -> Boolean): JsonNode {
            while (true) {
                val message = checkNotNull(messages.poll(5, TimeUnit.SECONDS)) { "기다리던 상태가 오지 않았다" }
                if (condition(message)) return message
            }
        }
    }

    private fun JsonNode.participant(user: User): JsonNode = this["participants"].toList().first { it["memberId"].asString() == user.id.toString() }

    private fun JsonNode.location(): JsonNode? = this["location"]?.takeUnless { it.isNull }

    private companion object {
        const val LAT = 37.49791
        const val SHARE = """{"period":"ONE_HOUR","timeZone":"Asia/Seoul"}"""
        val HTTL: RedisScript<Long> = RedisScript.of("return redis.call('HTTL', KEYS[1], 'FIELDS', 1, ARGV[1])[1]", Long::class.javaObjectType)
        const val NO_KEY = -2L
        const val POLICY_VIOLATION = 1008
    }
}
