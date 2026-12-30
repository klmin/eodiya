package com.klmin.eodiya

import com.klmin.eodiya.location.adapter.`in`.websocket.LiveRoomSocketHandler
import com.klmin.eodiya.location.application.port.out.LiveLocationPort
import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.LiveRoom
import com.klmin.eodiya.location.domain.Sharing
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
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
    private lateinit var testMembers: TestMembers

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
        friend.startSharing(otherRoom.id())
        owner.sendLocation(LAT)

        assertThat(friend.locationOf(owner, sharedRoom)).isNotNull()
        assertThat(friend.locationOf(owner, otherRoom.id())).isNull()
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
        friend.call("DELETE", "/api/rooms/$roomId/participants/me")

        listOf(owner, friend).forEach {
            assertThat(it.storedLocationTtl()).isEqualTo(NO_KEY)
            assertThat(it.sendLocation(LAT).statusCode()).isEqualTo(409)
            assertThat(it.storedLocationTtl()).isEqualTo(NO_KEY)
        }
    }

    @Test
    fun removedParticipantLosesLocationAndConnection() {
        val (owner, friend, roomId) = roomOfTwo()
        friend.startSharing(roomId)
        friend.sendLocation(LAT)
        val socket = friend.connect(roomId)
        socket.await { it["sharing"].asBoolean() }

        assertThat(owner.call("DELETE", "/api/rooms/$roomId/participants/${friend.id}").statusCode()).isEqualTo(200)

        assertThat(socket.closeCode()).isEqualTo(POLICY_VIOLATION)
        assertThat(friend.storedLocationTtl()).isEqualTo(NO_KEY)
        assertThat(friend.call("GET", "/api/rooms/$roomId/live").statusCode()).isEqualTo(404)
    }

    @Test
    fun deletingTheRoomTurnsEveryoneOff() {
        val (owner, friend, roomId) = roomOfTwo()
        friend.startSharing(roomId)
        friend.sendLocation(LAT)

        owner.call("DELETE", "/api/rooms/$roomId")

        assertThat(friend.storedLocationTtl()).isEqualTo(NO_KEY)
        assertThat(friend.call("GET", "/api/me/sharings").body()).isEqualTo("""{"sharings":[]}""")
    }

    // 끄기와 갱신이 어떤 순서로 겹쳐도 끈 뒤에 위치가 남지 않는다
    @Test
    fun turningOffWinsOverConcurrentUpdates() {
        val owner = user()
        val roomId = owner.openRoom().id()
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
        val members = List(20) { UUID.randomUUID() }
        val (first, last) = members.first() to members.last()
        val now = Instant.now(clock)
        val done = AtomicBoolean()
        Executors.newSingleThreadExecutor().use { pool ->
            val leaks = pool.submit(
                Callable {
                    var leaked = 0
                    while (!done.get()) {
                        val view = LiveRoom(liveLocationPort.findParticipants(roomId, members), latestMessageSeq = 0, now).viewedBy(last)!!
                        if (view.participants.first().location != null) leaked++
                    }
                    leaked
                },
            )
            repeat(1_000) {
                liveLocationPort.startSharing(Sharing(roomId, first, null), now)
                liveLocationPort.saveIfSharing(first, Coordinate(LAT, 127.0, 1.0), now)
                liveLocationPort.stopSharing(roomId, first, now)
                liveLocationPort.startSharing(Sharing(roomId, last, null), now)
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
        val untilOff = Sharing(UUID.randomUUID(), member, null)
        val endsSoon = Sharing(UUID.randomUUID(), member, soon)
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
        val otherRoom = owner.openRoom().id()
        assertThat(owner.setDestination(roomId, LAT).statusCode()).isEqualTo(409)
        owner.startSharing(roomId)
        owner.startSharing(otherRoom)
        friend.startSharing(roomId)
        assertThat(owner.setDestination(roomId, LAT).statusCode()).isEqualTo(204)

        // 정한 사람에게만 보인다
        assertThat(owner.call("GET", "/api/me/sharings").body()).contains("destination", LAT.toString())
        owner.sendLocation(LAT + 0.1)
        listOf("/api/rooms/$roomId/live", "/api/me/sharings").forEach { assertThat(friend.call("GET", it).body()).doesNotContain(LAT.toString()) }
        assertThat(friend.messages(roomId)).isEmpty()

        // 목적지에 켜 둔 다른 기기가 보낸 위치는 도착이 아니다
        assertThat(login(owner).sendLocation(LAT).statusCode()).isEqualTo(204)
        assertThat(friend.messages(roomId)).isEmpty()

        // 거의 동시에 여러 번 보내도 한 번만 알린다
        Executors.newFixedThreadPool(4).use { pool ->
            (1..8).map { pool.submit { owner.sendLocation(LAT) } }.forEach { it.get(10, TimeUnit.SECONDS) }
        }
        assertThat(friend.messages(roomId)).singleElement().asString().contains("도착")
        assertThat(friend.locationOf(owner, roomId)).isNull()
        assertThat(owner.sharedRooms()).containsExactly(otherRoom)
        assertThat(redis.hasKey("eodiya:destination:${owner.id}")).isFalse()
        assertThat(output.all).doesNotContain(LAT.toString())
    }

    @Test
    fun destinationDisappearsWithTheSharing() {
        val owner = user()
        val roomId = owner.openRoom().id()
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
        val untilOff = owner.openRoom().id()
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
        assertThat(owner.messages(roomId)).isEmpty()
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

        friend.call("DELETE", "/api/rooms/$roomId/participants/me")
        assertThat(socket.closeCode()).isEqualTo(POLICY_VIOLATION)
    }

    @Test
    fun socketSignalsNewMessagesWithoutTheirText() {
        val (owner, friend, roomId) = roomOfTwo()
        val socket = friend.connect(roomId)
        socket.await { it["latestMessageSeq"].asLong() == 0L }

        assertThat(owner.call("POST", "/api/rooms/$roomId/messages", """{"text":"어디야"}""").statusCode()).isEqualTo(201)

        val signal = socket.await { it["latestMessageSeq"].asLong() == 1L }
        assertThat(signal.toString()).doesNotContain("어디야")
        assertThat(friend.call("GET", "/api/rooms/$roomId/messages?after=0").body()).contains("어디야")
    }

    @Test
    fun socketRejectsOutsidersOtherOriginsAndGuests() {
        val (owner, _, roomId) = roomOfTwo()

        assertThat(user().connect(roomId).closeCode()).isEqualTo(POLICY_VIOLATION)
        assertThatThrownBy { owner.connect(roomId, "https://evil.example") }.isInstanceOf(ExecutionException::class.java)
        assertThatThrownBy { User(owner.id, "").connect(roomId) }.isInstanceOf(ExecutionException::class.java)
    }

    @Test
    fun heartbeatClosesSocketsOfLoggedOutMembers() {
        val (owner, friend, roomId) = roomOfTwo()
        val loggedOut = owner.connect(roomId)
        val stillIn = friend.connect(roomId)
        stillIn.await { true }
        owner.call("DELETE", "/api/session")

        liveRoomSocketHandler.heartbeat()

        assertThat(loggedOut.closeCode()).isEqualTo(POLICY_VIOLATION)
        stillIn.await { true }
    }

    @Test
    fun coordinatesAreNotLogged(output: CapturedOutput) {
        val owner = user()
        owner.startSharing(owner.openRoom().id())
        owner.sendLocation(LAT)
        assertThat(owner.call("PUT", "/api/me/location", """{"latitude":123.98765,"longitude":1,"accuracy":1}""").statusCode()).isEqualTo(400)
        assertThat(owner.call("PUT", "/api/me/location", """{"latitude":"x98.7654","longitude":1,"accuracy":1}""").statusCode()).isEqualTo(400)
        assertThat(owner.call("PUT", "/api/me/location", """{"latitude":null}""").statusCode()).isEqualTo(400)

        assertThat(output.all).doesNotContain(LAT.toString(), "123.98765", "98.7654")
    }

    @Test
    fun rejectsUnknownPeriodAndTimeZone() {
        val owner = user()
        val roomId = owner.openRoom().id()
        listOf("""{"period":"FOREVER","timeZone":"Asia/Seoul"}""", """{"period":"TODAY","timeZone":"Mars/Base"}""", """{"timeZone":"UTC"}""").forEach {
            assertThat(owner.call("PUT", "/api/rooms/$roomId/sharing", it).statusCode()).isEqualTo(400)
        }
    }

    private fun roomOfTwo(): Triple<User, User, String> {
        val owner = user()
        val friend = user()
        val room = owner.openRoom()
        friend.join(room)
        return Triple(owner, friend, room.id())
    }

    private fun user(): User {
        val email = "${UUID.randomUUID()}@example.com"
        return login(testMembers.signUp(email = email), email)
    }

    /** 같은 회원이 다른 기기로 로그인한다. */
    private fun login(user: User) = login(user.id, user.email)

    private fun login(id: UUID, email: String): User {
        val login = User(id, "").call("POST", "/api/session", """{"email":"$email","password":"correct-horse"}""")
        val session = login.headers().allValues("Set-Cookie").first { it.startsWith("EODIYA_SESSION=") }.substringBefore(";")
        return User(id, session, email)
    }

    private inner class User(val id: UUID, private val session: String, val email: String = "") {
        fun call(method: String, path: String, body: String? = null): HttpResponse<String> = http.send(
            HttpRequest.newBuilder(URI("http://localhost:$port$path"))
                .header("Cookie", "XSRF-TOKEN=t; $session")
                .header("X-XSRF-TOKEN", "t")
                .header("Content-Type", "application/json")
                .method(method, body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

        fun openRoom(): JsonNode = jsonMapper.readTree(call("POST", "/api/rooms", """{"name":"강남역"}""").body())

        fun join(room: JsonNode) = assertThat(call("POST", "/api/invitations/${room["inviteCode"].asString()}/participants").statusCode()).isEqualTo(200)

        fun startSharing(roomId: String) = assertThat(call("PUT", "/api/rooms/$roomId/sharing", SHARE).statusCode()).isEqualTo(200)

        fun sendLocation(latitude: Double) = call("PUT", "/api/me/location", """{"latitude":$latitude,"longitude":127.0276,"accuracy":10}""")

        fun locationOf(other: User, roomId: String): JsonNode? = jsonMapper.readTree(call("GET", "/api/rooms/$roomId/live").body()).participant(other).location()

        fun setDestination(roomId: String, latitude: Double) = call("PUT", "/api/rooms/$roomId/sharing/destination", """{"latitude":$latitude,"longitude":127.0276}""")

        fun sharedRooms(): List<String> = jsonMapper.readTree(call("GET", "/api/me/sharings").body())["sharings"].toList().map { it["roomId"].asString() }

        fun messages(roomId: String): List<String> = jsonMapper.readTree(call("GET", "/api/rooms/$roomId/messages?after=0").body())["messages"].toList().map { it["text"].asString() }

        fun storedLocationTtl(): Long = redis.getExpire("eodiya:location:$id")!!

        fun connect(roomId: String, origin: String = "http://localhost:$port"): Socket {
            val socket = Socket()
            http.newWebSocketBuilder()
                .header("Cookie", session.ifEmpty { "none=1" })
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

    private fun JsonNode.id(): String = this["id"].asString()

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
