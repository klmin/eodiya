package com.klmin.eodiya

import com.klmin.eodiya.common.security.Identity
import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import com.klmin.eodiya.testing.EventExamples
import org.apache.kafka.clients.producer.ProducerRecord
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Testcontainers
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class, PushFlowTests.FakePushConfig::class)
@Testcontainers(disabledWithoutDocker = true)
class PushFlowTests {

    class FakePush : SendPushPort {
        val sent = LinkedBlockingQueue<Pair<String, PushMessage>>()

        @Volatile
        var gone = false
        override val publicKey = "key"

        override fun send(subscription: PushSubscription, message: PushMessage): Boolean {
            sent += subscription.endpoint.substringAfterLast("/") to message
            return !gone
        }

        fun next(): Pair<String, PushMessage>? = sent.poll(10, TimeUnit.SECONDS)
    }

    @TestConfiguration(proxyBeanMethods = false)
    class FakePushConfig {
        @Bean
        @Primary
        fun fakePush() = FakePush()
    }

    @Autowired
    private lateinit var fakePush: FakePush

    @Autowired
    private lateinit var clock: Clock

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    @Autowired
    private lateinit var kafkaTemplate: KafkaTemplate<String, String>

    private val roomId = UUID.randomUUID()
    private val member = UUID.randomUUID()
    private val phone = login()
    private val laptop = login()

    @BeforeEach
    fun reset() {
        fakePush.gone = false
        fakePush.sent.clear()
    }

    @Test
    fun notifiesEveryDeviceOfTheRecipients() {
        subscribe(phone, "phone")
        subscribe(laptop, "laptop")

        messageSent(member, "어디야?")

        val received = listOf(fakePush.next()!!, fakePush.next()!!)
        assertThat(received.map { it.first }).containsExactlyInAnyOrder("phone", "laptop")
        assertThat(received.first().second).isEqualTo(PushMessage(roomId, "가족", "방장: 어디야?"))

        // 받을 사람이 아니면 오지 않는다. 다음 것이 먼저 오는 것으로 안다
        messageSent(UUID.randomUUID(), "다른 사람에게")
        unsubscribe(laptop)
        messageSent(member, "하나만")
        assertThat(fakePush.next()).isEqualTo("phone" to PushMessage(roomId, "가족", "방장: 하나만"))
    }

    // 방의 알림을 꺼 받을 사람에 없어도, 부르면 온다. 새 메시지 알림에 덮이지 않는다
    @Test
    fun callsThoseMentionedDifferently() {
        val other = Identity(UUID.randomUUID(), UUID.randomUUID().toString())
        subscribe(phone, "phone")
        subscribe(other, "other")

        publish("eodiya.chat", "message-sent.v1", EventExamples.messageSent(roomId, UUID.randomUUID(), listOf(other.principal), preview = "@민 어디야?", mentioned = listOf(member)))
        publish("eodiya.chat", "message-sent.v1", EventExamples.messageSent(roomId, UUID.randomUUID(), listOf(member), preview = "@민 빨리", mentioned = listOf(member)))

        val received = mapOf(fakePush.next()!!, fakePush.next()!!)
        assertThat(received["other"]).isEqualTo(PushMessage(roomId, "가족", "방장: @민 어디야?"))
        assertThat(received.getValue("phone").body).isEqualTo("📣 방장 님이 불렀어요: @민 어디야?")
        assertThat(received.getValue("phone").topic).isNotEqualTo(roomId)
        // 부른 사람에게 보통의 알림을 한 번 더 보내지 않는다
        assertThat(fakePush.next()?.second?.body).isEqualTo("📣 방장 님이 불렀어요: @민 빨리")
        assertThat(fakePush.sent.poll(1, TimeUnit.SECONDS)).isNull()
    }

    @Test
    fun remindsOfAnAppointmentUnlessItStarted() {
        subscribe(phone, "phone")
        fun soon(startsAt: Instant) = publish("eodiya.appointment", "appointment-soon.v1", EventExamples.appointmentSoon(roomId, startsAt, listOf(member)))

        soon(Instant.EPOCH)
        soon(Instant.now(clock) + Duration.ofMinutes(20))

        val (_, push) = fakePush.next()!!
        assertThat(push.title to push.body).isEqualTo("가족" to "📅 곧 약속이에요: 강남역 11번 출구")
        // 꺼져 있던 기기에 시작한 뒤에 뜨지 않고, 새 메시지 알림에 덮이지 않는다
        assertThat(push.validFor).isBetween(Duration.ofMinutes(15), Duration.ofMinutes(20))
        assertThat(push.topic).isNotEqualTo(roomId)
        assertThat(fakePush.sent.poll(1, TimeUnit.SECONDS)).isNull()

        soon(Instant.now(clock) + Duration.ofMinutes(119))
        assertThat(fakePush.next()!!.second.body).isEqualTo("📅 약 2시간 뒤 약속이에요: 강남역 11번 출구")
    }

    @Test
    fun forgetsTheDeviceWhenItsLoginEnds() {
        subscribe(phone, "phone")
        subscribe(laptop, "laptop")

        loginEnded(phone)
        await().until { endpointOf(phone) == null }
        // 로그아웃과 엇갈려 늦게 도착한 요청이 알림을 되살리면 안 된다
        subscribe(phone, "phone")

        messageSent(member, "로그아웃 뒤")
        assertThat(fakePush.next()?.first).isEqualTo("laptop")
        assertThat(fakePush.sent.poll(1, TimeUnit.SECONDS)).isNull()
    }

    // 로그아웃하지 않은 앞사람의 알림이, 같은 브라우저를 쓰는 다음 사람에게 뜨면 안 된다
    @Test
    fun givesTheDeviceToWhoeverSubscribedLast() {
        val other = Identity(UUID.randomUUID(), UUID.randomUUID().toString())
        subscribe(phone, "shared")
        subscribe(other, "shared")

        messageSent(member, "앞사람에게")
        messageSent(other.principal, "다음 사람에게")

        assertThat(fakePush.next()?.second?.body).isEqualTo("방장: 다음 사람에게")
    }

    // 앞사람의 로그아웃과 엇갈려 늦게 온 등록이, 새로 로그인한 사람의 알림을 없애면 안 된다
    @Test
    fun lateSubscriptionOfAnEndedLoginLeavesTheNewOneAlone() {
        val other = Identity(UUID.randomUUID(), UUID.randomUUID().toString())
        subscribe(phone, "handed-over")
        loginEnded(phone)
        await().until { endpointOf(phone) == null }
        subscribe(other, "handed-over")

        subscribe(phone, "handed-over")

        messageSent(other.principal, "새로 로그인한 사람에게")
        assertThat(fakePush.next()?.first).isEqualTo("handed-over")
    }

    // 구독을 저장한 곳이 오래 멈춰도 로그아웃을 놓치지 않는다
    @Test
    fun keepsTryingUntilTheLoginEnds() {
        jdbcClient.sql("alter table push_subscriptions rename to push_subscriptions_away").update()
        try {
            loginEnded(phone)
            Thread.sleep(OUTAGE.toMillis())
        } finally {
            jdbcClient.sql("alter table push_subscriptions_away rename to push_subscriptions").update()
        }

        await().atMost(Duration.ofSeconds(20)).until {
            jdbcClient.sql("select count(*) from push_subscriptions where login_id = ?").param(phone.loginId).query(Int::class.java).single() == 1
        }
    }

    @Test
    fun forgetsSubscriptionsThePushServiceNoLongerKnows() {
        subscribe(phone, "phone")
        fakePush.gone = true

        messageSent(member, "구독 없음")

        await().until { endpointOf(phone) == null }
    }

    @Test
    fun ignoresLoginsThatWereNotUsedForLong() {
        subscribe(phone, "phone")
        subscribe(laptop, "laptop")
        jdbcClient.sql("update push_subscriptions set expires_at = now() where login_id = ?").param(phone.loginId).update()

        messageSent(member, "오랜만")

        assertThat(fakePush.next()?.first).isEqualTo("laptop")
        assertThat(fakePush.sent.poll(1, TimeUnit.SECONDS)).isNull()
    }

    // 읽지 못하는 이벤트 하나가 뒤의 알림을 모두 막으면 안 된다
    @Test
    fun skipsEventsItCannotRead() {
        subscribe(phone, "phone")

        publish("eodiya.chat", "message-sent.v1", """{"roomId":"아님"}""")
        publish("eodiya.chat", "message-edited.v1", "{}")
        messageSent(member, "읽을 수 있는 것")

        assertThat(fakePush.next()?.second?.body).isEqualTo("방장: 읽을 수 있는 것")
    }

    @Test
    fun needsIdentityAndKnownPushService() {
        mockMvc.get("/api/push/key").andExpect { status { isUnauthorized() } }
        mockMvc.get("/api/push/key") { header("Authorization", "Bearer eyJhbGciOiJub25lIn0.e30.") }.andExpect { status { isUnauthorized() } }
        mockMvc.get("/api/push/key") { with(authentication(phone)) }.andExpect { jsonPath("$.publicKey") { value("key") } }
        subscribe(phone, "a", host = "169.254.169.254", expected = 400)
    }

    private fun login() = Identity(member, UUID.randomUUID().toString())

    private fun endpointOf(login: Identity) = jdbcClient.sql("select endpoint from push_subscriptions where login_id = ?")
        .param(login.loginId).query { rs, _ -> rs.getString(1) }.list().firstOrNull()

    private fun messageSent(recipient: UUID, preview: String) = publish(
        "eodiya.chat",
        "message-sent.v1",
        EventExamples.messageSent(roomId, sender = UUID.randomUUID(), recipients = listOf(recipient), preview = preview),
    )

    private fun loginEnded(login: Identity) = publish("eodiya.login", "login-ended.v1", EventExamples.loginEnded(login.principal, listOf(login.loginId)))

    private fun publish(topic: String, type: String, payload: String) {
        val record = ProducerRecord(topic, "key", payload)
        record.headers().add("eventType", type.toByteArray())
        kafkaTemplate.send(record).get()
    }

    private fun unsubscribe(login: Identity) {
        mockMvc.delete("/api/me/push-subscription") { with(authentication(login)) }.andExpect { status { isNoContent() } }
    }

    private fun subscribe(login: Identity, device: String, host: String = "fcm.googleapis.com", expected: Int = 204) {
        fun bytes(size: Int) = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(size))
        mockMvc.put("/api/me/push-subscription") {
            with(authentication(login))
            contentType = MediaType.APPLICATION_JSON
            content = """{"endpoint":"https://$host/fcm/send/$device","p256dh":"${bytes(65)}","auth":"${bytes(16)}"}"""
        }.andExpect { status { isEqualTo(expected) } }
    }

    private companion object {
        /** 다른 이벤트를 포기하는 1분보다 길게 */
        val OUTAGE: Duration = Duration.ofSeconds(75)
    }
}
