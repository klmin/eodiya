package com.klmin.eodiya

import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import jakarta.servlet.http.Cookie
import org.apache.kafka.clients.producer.ProducerRecord
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.Base64
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

// 세션 쿠키 이름은 내장 톰캣에 적용되므로 실제 서버 환경으로 띄운다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class, PushFlowTests.FakePushConfig::class)
@Testcontainers(disabledWithoutDocker = true)
class PushFlowTests {

    class FakePush : SendPushPort {
        val sent = LinkedBlockingQueue<Pair<String, PushMessage>>()
        var gone = false
        override val publicKey = "key"

        override fun send(subscription: PushSubscription, message: PushMessage): Boolean {
            sent += subscription.endpoint.substringAfterLast("/") to message
            return !gone
        }

        fun next(): Pair<String, PushMessage>? = sent.poll(5, TimeUnit.SECONDS)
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
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var kafkaTemplate: KafkaTemplate<String, String>

    private val roomId = UUID.randomUUID()
    private val friendEmail = "${UUID.randomUUID()}@example.com"

    @Test
    fun notifiesRecipientsUntilTheDeviceLogsOut() {
        val friend = testMembers.signUp("친구", friendEmail)
        val phone = login().also { subscribe(it, "phone") }
        val laptop = login().also { subscribe(it, "laptop") }

        messageSent(friend, "어디야?")
        val received = listOf(fakePush.next()!!, fakePush.next()!!)
        assertThat(received.map { it.first }).containsExactlyInAnyOrder("phone", "laptop")
        assertThat(received.first().second).isEqualTo(PushMessage(roomId, "가족", "방장: 어디야?"))
        // 받을 사람이 아니면 오지 않는다. 뒤의 확인에서 섞여 나오지 않는 것으로 안다
        messageSent(UUID.randomUUID(), "다른 사람에게")

        mockMvc.delete("/api/session") {
            cookie(phone)
            with(csrf())
        }.andExpect { status { isNoContent() } }
        fakePush.gone = true
        messageSent(friend, "로그아웃 뒤")
        assertThat(fakePush.next()).isEqualTo("laptop" to PushMessage(roomId, "가족", "방장: 로그아웃 뒤"))
        fakePush.gone = false

        // 푸시 서비스가 없어진 구독이라고 하면 지운다. 다시 켜면 온다
        Thread.sleep(200)
        messageSent(friend, "구독 없음")
        subscribe(laptop, "laptop-2")
        messageSent(friend, "다시 켬")
        assertThat(generateSequence { fakePush.sent.poll(2, TimeUnit.SECONDS) }.map { it.first }.toSet()).containsExactly("laptop-2")
    }

    // 읽지 못하는 이벤트 하나가 뒤의 알림을 모두 막으면 안 된다
    @Test
    fun skipsEventsItCannotRead() {
        val friend = testMembers.signUp("친구", friendEmail)
        subscribe(login(), "phone")

        publish("message-sent.v1", """{"roomId":"아님"}""")
        publish("message-edited.v1", "{}")
        messageSent(friend, "읽을 수 있는 것")

        assertThat(fakePush.next()).isEqualTo("phone" to PushMessage(roomId, "가족", "방장: 읽을 수 있는 것"))
    }

    @Test
    fun needsLoginAndKnownPushService() {
        mockMvc.get("/api/push/key").andExpect { status { isUnauthorized() } }
        testMembers.signUp("친구", friendEmail)
        val session = login()
        mockMvc.get("/api/push/key") { cookie(session) }.andExpect { jsonPath("$.publicKey") { value("key") } }
        subscribe(session, "a", host = "169.254.169.254", expected = 400)
    }

    private fun messageSent(recipient: UUID, preview: String) = publish(
        "message-sent.v1",
        EventExamples.messageSent(roomId, sender = UUID.randomUUID(), recipients = listOf(recipient), preview = preview),
    )

    private fun publish(type: String, payload: String) {
        val record = ProducerRecord("eodiya.chat", roomId.toString(), payload)
        record.headers().add("eventType", type.toByteArray())
        kafkaTemplate.send(record).get()
    }

    private fun login(): Cookie = checkNotNull(
        mockMvc.post("/api/session") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"email":"$friendEmail","password":"${TestMembers.PASSWORD}"}"""
            with(csrf())
        }.andReturn().response.getCookie("EODIYA_SESSION"),
    )

    private fun subscribe(session: Cookie, device: String, host: String = "fcm.googleapis.com", expected: Int = 204) {
        fun bytes(size: Int) = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(size))
        mockMvc.put("/api/me/push-subscription") {
            cookie(session)
            with(csrf())
            contentType = MediaType.APPLICATION_JSON
            content = """{"endpoint":"https://$host/fcm/send/$device","p256dh":"${bytes(65)}","auth":"${bytes(16)}"}"""
        }.andExpect { status { isEqualTo(expected) } }
    }
}
