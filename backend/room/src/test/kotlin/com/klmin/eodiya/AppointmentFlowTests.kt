package com.klmin.eodiya

import com.klmin.eodiya.appointment.application.port.`in`.FollowAppointmentsUseCase
import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ManageRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.MuteRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.domain.Room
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
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** 스케줄러가 뒤에서 같이 돌 수 있어, 누가 알렸는지가 아니라 몇 번 알렸는지를 본다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class AppointmentFlowTests {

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
    private lateinit var muteRoomUseCase: MuteRoomUseCase

    @Autowired
    private lateinit var readMessagesUseCase: ReadMessagesUseCase

    @Autowired
    private lateinit var followAppointmentsUseCase: FollowAppointmentsUseCase

    private val owner by lazy { testMembers.signUp("방장") }
    private val friend by lazy { testMembers.signUp("친구") }
    private val room: Room by lazy { openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room.also { joinRoomUseCase.join(it.inviteCode.value, friend) } }
    private lateinit var wal: WalEvents

    @BeforeEach
    fun openWal() {
        wal = WalEvents(jdbcClient, "appointment_flow_tests")
    }

    @AfterEach
    fun closeWal() = wal.close()

    @Test
    fun anyoneInTheRoomSetsChangesAndCancels() {
        val startsAt = after(Duration.ofDays(1))
        // 없으면 null 이 아니라 필드가 없다
        assertThat(String(call(HttpMethod.GET, owner).second)).isEqualTo("{}")

        repeat(2) { assertThat(set(owner, "강남역", startsAt)).isEqualTo(204) }
        assertThat(appointment(friend)!!["place"].asString()).isEqualTo("강남역")
        assertThat(Instant.parse(appointment(friend)!!["startsAt"].asString())).isEqualTo(startsAt)
        assertThat(set(friend, "홍대입구역", startsAt)).isEqualTo(204)
        repeat(2) { assertThat(call(HttpMethod.DELETE, owner).first).isEqualTo(204) }

        assertThat(appointment(owner)).isNull()
        // 달라진 것이 있을 때만 말한다
        assertThat(messages()).satisfiesExactly(
            { assertThat(it).startsWith("📅 약속을 정했어요: ").endsWith(", 강남역") },
            { assertThat(it).startsWith("📅 약속을 바꿨어요: ").endsWith(", 홍대입구역") },
            { assertThat(it).isEqualTo("📅 약속을 취소했어요.") },
        )
    }

    @Test
    fun outsidersNeitherSeeNorChangeIt() {
        val startsAt = after(Duration.ofDays(1))
        set(owner, "강남역", startsAt)
        leaveRoomUseCase.leave(room.id, friend)

        listOf(friend, testMembers.signUp()).forEach {
            assertThat(call(HttpMethod.GET, it).first).isEqualTo(404)
            assertThat(set(it, "다른 곳", startsAt)).isEqualTo(404)
            assertThat(call(HttpMethod.DELETE, it).first).isEqualTo(404)
        }
        assertThat(appointment(owner)!!["place"].asString()).isEqualTo("강남역")
    }

    @Test
    fun rejectsBadInput() {
        assertThat(call(HttpMethod.PUT, owner, "{}").first).isEqualTo(400)
        assertThat(call(HttpMethod.PUT, owner, """{"place":"강남역","startsAt":"내일","timeZone":"Asia/Seoul"}""").first).isEqualTo(400)
        assertThat(set(owner, "강남역", after(Duration.ofMinutes(-1)))).isEqualTo(400)
        assertThat(set(owner, "강남역", after(Duration.ofDays(1)), timeZone = "어디/거기")).isEqualTo(400)
        assertThat(set(owner, "가".repeat(51), after(Duration.ofDays(1)))).isEqualTo(400)
        assertThat(messages()).isEmpty()
    }

    // 여러 서버가 같이 찾아도 한 번만 알리고, 알림을 끈 사람은 뺀다
    @Test
    fun remindsOnceBeforeItStarts() {
        val muted = testMembers.signUp()
        joinRoomUseCase.join(room.inviteCode.value, muted)
        muteRoomUseCase.setMuted(room.id, muted, true)
        set(owner, "강남역 11번 출구", after(Duration.ofDays(1)))
        remindAll()
        assertThat(reminders()).isEmpty()

        val soon = startAt(after(Duration.ofMinutes(20)))
        Executors.newFixedThreadPool(4).use { pool -> pool.invokeAll(List(4) { Callable { remindAll() } }).forEach { it.get() } }

        val sent = reminders().single()
        assertThat(sent["recipientIds"].toList().map { it.asString() }).containsExactlyInAnyOrder("$owner", "$friend")
        assertThat(sent).isEqualTo(jsonMapper.readTree(EventExamples.appointmentSoon(room.id, soon, sent["recipientIds"].toList().map { UUID.fromString(it.asString()) })))

        // 시각을 바꾸면 새로 알린다
        set(friend, "강남역 11번 출구", after(Duration.ofDays(2)))
        startAt(after(Duration.ofMinutes(20)))
        remindAll()
        assertThat(reminders()).hasSize(1)
    }

    @Test
    fun everyoneSeesWhoIsComing() {
        val startsAt = after(Duration.ofDays(1))
        set(owner, "강남역", startsAt)
        assertThat(answers(owner)).isEmpty()

        repeat(2) { assertThat(answer(owner, "강남역", startsAt, going = true)).isEqualTo(204) }
        assertThat(answer(friend, "강남역", startsAt, going = true)).isEqualTo(204)
        assertThat(answer(friend, "강남역", startsAt, going = false)).isEqualTo(204)

        assertThat(answers(friend)).isEqualTo(mapOf(owner to true, friend to false))
        // 같은 답은 다시 말하지 않는다
        assertThat(messages().drop(1)).containsExactly("🙋 약속에 갈게요.", "🙋 약속에 갈게요.", "🙅 약속에 못 가요.")

        leaveRoomUseCase.leave(room.id, friend)
        assertThat(answers(owner)).isEqualTo(mapOf(owner to true))
        assertThat(answer(friend, "강남역", startsAt, going = true)).isEqualTo(404)
    }

    // 답은 그 시각과 장소에 한 것이다
    @Test
    fun asksAgainWhenTheAppointmentChanges() {
        val startsAt = after(Duration.ofDays(1))
        assertThat(answer(owner, "강남역", startsAt, going = true)).isEqualTo(409)
        set(owner, "강남역", startsAt)
        answer(friend, "강남역", startsAt, going = true)

        set(owner, "홍대입구역", startsAt)

        assertThat(answers(owner)).isEmpty()
        assertThat(answer(friend, "강남역", startsAt, going = true)).isEqualTo(409)
        assertThat(answer(friend, "홍대입구역", startsAt.plusSeconds(60), going = true)).isEqualTo(409)
        assertThat(answer(friend, "홍대입구역", startsAt, going = true)).isEqualTo(204)

        // 취소하면 답도 남지 않는다
        call(HttpMethod.DELETE, owner)
        set(owner, "홍대입구역", startsAt)
        assertThat(answers(owner)).isEmpty()
    }

    @Test
    fun doesNotRemindWhoIsNotComing() {
        val startsAt = after(Duration.ofDays(1))
        set(owner, "강남역", startsAt)
        answer(friend, "강남역", startsAt, going = false)
        startAt(after(Duration.ofMinutes(20)))

        remindAll()

        assertThat(reminders().single()["recipientIds"].toList().map { it.asString() }).containsExactly("$owner")
        // 알렸다고 저장해도 답은 그대로다
        assertThat(answers(owner)).isEqualTo(mapOf(friend to false))
    }

    @Test
    fun doesNotRemindWhatAlreadyStarted() {
        set(owner, "강남역", after(Duration.ofDays(1)))
        startAt(after(Duration.ofMinutes(-1)))

        remindAll()

        assertThat(reminders()).isEmpty()
        // 만나는 동안에는 아직 보인다
        assertThat(appointment(owner)).isNotNull()
    }

    // 지난 약속은 어디에 있었는지의 기록이 된다
    @Test
    fun forgetsWhatIsOver() {
        set(owner, "강남역", after(Duration.ofDays(1)))
        startAt(after(Duration.ofHours(-3)))
        assertThat(appointment(owner)).isNull()

        followAppointmentsUseCase.forgetOver()

        assertThat(stored()).isZero()
    }

    @Test
    fun repeatsUntilItIsCancelled() {
        val startsAt = after(Duration.ofDays(1))
        set(owner, "강남역", startsAt, repeat = "WEEKLY")
        assertThat(appointment(friend)!!["repeat"].asString()).isEqualTo("WEEKLY")
        answer(friend, "강남역", startsAt, going = true)

        // 끝나면 스케줄러가 넘기기 전에도 다음 것이 보이고, 답은 새로 받는다
        val over = startAt(after(Duration.ofHours(-3)))
        val next = over + Duration.ofDays(7)
        assertThat(startsAt()).isEqualTo(next)
        assertThat(answers(owner)).isEmpty()
        assertThat(answer(friend, "강남역", over, going = true)).isEqualTo(409)

        startAt(over)
        do {
            val more = followAppointmentsUseCase.repeatNext()
        } while (more)
        followAppointmentsUseCase.forgetOver()
        assertThat(stored()).isEqualTo(1)
        assertThat(startsAt()).isEqualTo(next)
        assertThat(answers(owner)).isEmpty()

        // 넘어간 것도 시작 전에 알린다
        startAt(after(Duration.ofMinutes(20)))
        remindAll()
        assertThat(reminders()).hasSize(1)

        call(HttpMethod.DELETE, owner)
        assertThat(stored()).isZero()
    }

    @Test
    fun movesOnlyTheOneTheySaw() {
        val startsAt = after(Duration.ofDays(1))
        val to = startsAt + Duration.ofHours(2)
        set(owner, "강남역", startsAt)
        assertThat(move(friend, startsAt, to)).isEqualTo(409)
        set(owner, "강남역", startsAt, repeat = "DAILY")
        answer(friend, "강남역", startsAt, going = true)
        assertThat(move(friend, startsAt, startsAt + Duration.ofDays(1))).isEqualTo(400)
        assertThat(move(testMembers.signUp(), startsAt, to)).isEqualTo(404)

        assertThat(move(friend, startsAt, to)).isEqualTo(204)
        assertThat(move(owner, startsAt, to)).isEqualTo(409)

        assertThat(startsAt()).isEqualTo(to)
        assertThat(answers(owner)).isEmpty()
        assertThat(messages().last()).startsWith("📅 이번 약속만 시각을 바꿨어요: ").endsWith(", 강남역 (매일)")
        // 저장하고 다시 읽어도 다음 것은 원래 시각이다
        assertThat(skip(owner, to)).isEqualTo(204)
        assertThat(startsAt()).isEqualTo(startsAt + Duration.ofDays(1))
    }

    @Test
    fun endsAfterTheLastDay() {
        fun setTwoDays(): Instant = after(Duration.ofDays(1)).also {
            call(HttpMethod.DELETE, owner)
            assertThat(set(owner, "강남역", it, repeat = "DAILY", until = day(it).plusDays(1))).isEqualTo(204)
        }
        val startsAt = setTwoDays()
        assertThat(appointment(friend)!!["until"].asString()).isEqualTo("${day(startsAt).plusDays(1)}")
        assertThat(set(owner, "강남역", startsAt, repeat = "DAILY", until = day(startsAt).minusDays(1))).isEqualTo(400)

        // 마지막 것까지 건너뛰면 없어진다
        assertThat(List(2) { skip(owner, startsAt + Duration.ofDays(it.toLong())) }).containsOnly(204)
        assertThat(messages().last()).isEqualTo("📅 이번 약속은 건너뛰어요. 마지막 약속이라 더는 없어요.")
        assertThat(stored()).isZero()

        // 마지막 것이 끝나면 보이지 않고, 스케줄러가 지운다
        setTwoDays()
        startAt(after(Duration.ofDays(-3)))
        jdbcClient.sql("update appointments set repeats_until = ? where room_id = ?").params(day(after(Duration.ofDays(-2))), room.id).update()
        assertThat(appointment(owner)).isNull()
        do {
            val more = followAppointmentsUseCase.repeatNext()
        } while (more)
        assertThat(stored()).isZero()
    }

    @Test
    fun skipsOnlyTheOneTheySaw() {
        val startsAt = after(Duration.ofDays(1))
        set(owner, "강남역", startsAt)
        assertThat(skip(friend, startsAt)).isEqualTo(409)

        // 되풀이만 바꾸면 답은 그대로다
        answer(friend, "강남역", startsAt, going = true)
        set(owner, "강남역", startsAt, repeat = "DAILY")
        assertThat(answers(owner)).isEqualTo(mapOf(friend to true))

        assertThat(skip(friend, startsAt)).isEqualTo(204)
        assertThat(skip(owner, startsAt)).isEqualTo(409)

        assertThat(startsAt()).isEqualTo(startsAt + Duration.ofDays(1))
        assertThat(answers(owner)).isEmpty()
        assertThat(messages().last()).startsWith("📅 이번 약속은 건너뛰어요. 다음 약속: ").endsWith(", 강남역 (매일)")
        assertThat(skip(testMembers.signUp(), startsAt)).isEqualTo(404)
        assertThat(call(HttpMethod.POST, owner, "{}", path = "/skip").first).isEqualTo(400)
    }

    @Test
    fun disappearsWithTheRoom() {
        set(owner, "강남역", after(Duration.ofDays(1)))
        assertThat(stored()).isEqualTo(1)
        manageRoomUseCase.delete(room.id, owner)
        assertThat(stored()).isZero()

        val alone = openRoomUseCase.open(OpenRoomCommand(owner, "혼자")).room
        set(owner, "강남역", after(Duration.ofDays(1)), alone.id)
        leaveRoomUseCase.leave(alone.id, owner)
        assertThat(stored(alone.id)).isZero()
    }

    @Test
    fun remindsEachPersonWhenTheyChose() {
        val late = testMembers.signUp()
        joinRoomUseCase.join(room.inviteCode.value, late)
        set(owner, "강남역", after(Duration.ofDays(1)))
        assertThat(chooseReminder(friend, "HOURS_2")).isEqualTo(204)
        assertThat(chooseReminder(late, "MINUTES_10")).isEqualTo(204)
        assertThat(chooseReminder(testMembers.signUp(), "MINUTES_10")).isEqualTo(404)
        fun sentTo() = reminders().map { sent -> sent["recipientIds"].joinToString { it.asString() } }

        startAt(after(Duration.ofMinutes(100)))
        remindAll()
        assertThat(sentTo()).containsExactly("$friend")
        remindAll()
        assertThat(sentTo()).isEmpty()

        // 30분 전이 되면 그때를 고른 사람에게만 간다. 앞에서 알린 사람에게 또 가지 않는다
        val startsAt = after(Duration.ofMinutes(25))
        jdbcClient.sql("update appointments set starts_at = ?, remind_at = ? where room_id = ?").param(Timestamp.from(startsAt)).param(Timestamp.from(startsAt - Duration.ofHours(1))).param(room.id).update()
        remindAll()
        assertThat(sentTo()).containsExactly("$owner")
    }

    @Test
    fun givesACalendarFileToWhoIsInTheRoom() {
        assertThat(call(HttpMethod.GET, owner, path = "/calendar.ics").first).isEqualTo(404)
        set(owner, "강남역", after(Duration.ofDays(1)), repeat = "WEEKLY")

        val (status, body) = call(HttpMethod.GET, friend, path = "/calendar.ics")
        assertThat(status).isEqualTo(200)
        assertThat(String(body)).startsWith("BEGIN:VCALENDAR\r\n").contains("SUMMARY:가족\r\n", "LOCATION:강남역\r\n", "RRULE:FREQ=WEEKLY\r\n")
        assertThat(call(HttpMethod.GET, testMembers.signUp("남"), path = "/calendar.ics").first).isEqualTo(404)
    }

    private fun after(duration: Duration): Instant = (clock.instant() + duration).truncatedTo(ChronoUnit.SECONDS)

    private fun day(time: Instant): LocalDate = time.atZone(ZoneId.of("Asia/Seoul")).toLocalDate()

    /** 시간이 흐른 것처럼 시작을 당긴다. */
    private fun startAt(startsAt: Instant): Instant {
        jdbcClient.sql("update appointments set starts_at = ?, remind_at = ?, local_time = ? where room_id = ?").param(Timestamp.from(startsAt)).param(Timestamp.from(startsAt - Duration.ofHours(2))).param(startsAt.atZone(ZoneId.of("Asia/Seoul")).toLocalTime()).param(room.id).update()
        return startsAt
    }

    private fun remindAll() {
        do {
            val more = followAppointmentsUseCase.remindNext()
        } while (more)
    }

    private fun reminders(): List<JsonNode> = wal.take("appointment-soon.v1").filter { it["roomId"].asString() == room.id.toString() }

    private fun stored(roomId: UUID = room.id) = jdbcClient.sql("select count(*) from appointments where room_id = ?").param(roomId).query(Int::class.java).single()

    private fun messages() = readMessagesUseCase.list(ListMessagesQuery(room.id, owner, MessageCursor.Before(null), 50)).messages.map { it.message.text }

    private fun appointment(member: UUID): JsonNode? = call(HttpMethod.GET, member).let { (status, body) ->
        assertThat(status).isEqualTo(200)
        jsonMapper.readTree(body)["appointment"]
    }

    private fun set(member: UUID, place: String, startsAt: Instant, roomId: UUID = room.id, timeZone: String = "Asia/Seoul", repeat: String? = null, until: LocalDate? = null): Int = call(HttpMethod.PUT, member, """{"place":"$place","startsAt":"$startsAt","timeZone":"$timeZone","repeat":${repeat?.let { "\"$it\"" }},"until":${until?.let { "\"$it\"" }}}""", roomId).first

    private fun skip(member: UUID, startsAt: Instant): Int = call(HttpMethod.POST, member, """{"startsAt":"$startsAt"}""", path = "/skip").first

    private fun move(member: UUID, startsAt: Instant, to: Instant): Int = call(HttpMethod.POST, member, """{"startsAt":"$startsAt","to":"$to"}""", path = "/move").first

    private fun chooseReminder(member: UUID, reminder: String): Int = mockMvc.request(HttpMethod.PUT, "/api/rooms/${room.id}/reminder") {
        with(authentication(UsernamePasswordAuthenticationToken.authenticated(member, null, emptyList())))
        contentType = MediaType.APPLICATION_JSON
        content = """{"reminder":"$reminder"}"""
    }.andReturn().response.status

    private fun startsAt(): Instant = Instant.parse(appointment(owner)!!["startsAt"].asString())

    private fun answers(member: UUID): Map<UUID, Boolean> = appointment(member)!!["answers"].associate { UUID.fromString(it["memberId"].asString()) to it["going"].asBoolean() }

    private fun answer(member: UUID, place: String, startsAt: Instant, going: Boolean): Int = call(HttpMethod.PUT, member, """{"place":"$place","startsAt":"$startsAt","going":$going}""", path = "/answer").first

    private fun call(method: HttpMethod, member: UUID, json: String? = null, roomId: UUID = room.id, path: String = ""): Pair<Int, ByteArray> = mockMvc.request(method, "/api/rooms/$roomId/appointment$path") {
        with(authentication(UsernamePasswordAuthenticationToken.authenticated(member, null, emptyList())))
        json?.let {
            contentType = MediaType.APPLICATION_JSON
            content = it
        }
    }.andReturn().response.let { it.status to it.contentAsByteArray }
}
