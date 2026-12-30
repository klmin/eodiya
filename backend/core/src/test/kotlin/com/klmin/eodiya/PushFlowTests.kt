package com.klmin.eodiya

import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import jakarta.servlet.http.Cookie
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
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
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
    private lateinit var openRoomUseCase: OpenRoomUseCase

    @Autowired
    private lateinit var joinRoomUseCase: JoinRoomUseCase

    @Autowired
    private lateinit var leaveRoomUseCase: LeaveRoomUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @Autowired
    private lateinit var taskExecutor: ThreadPoolTaskExecutor

    private val friendEmail = "${UUID.randomUUID()}@example.com"

    @Test
    fun notifiesOtherParticipantsUntilTheDeviceLogsOut() {
        val owner = testMembers.signUp("방장")
        val friend = testMembers.signUp("친구", friendEmail)
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)
        val phone = login().also { subscribe(it, "phone") }
        val laptop = login().also { subscribe(it, "laptop") }

        send(room.id, owner, "어디야?")
        val received = listOf(fakePush.next()!!, fakePush.next()!!)
        assertThat(received.map { it.first }).containsExactlyInAnyOrder("phone", "laptop")
        assertThat(received.first().second).isEqualTo(PushMessage(room.id, "가족", "방장: 어디야?"))
        // 내가 보낸 것은 내 기기에 오지 않는다. 뒤의 확인에서 섞여 나오지 않는 것으로 안다
        send(room.id, friend, "가는 중")

        mockMvc.delete("/api/session") {
            cookie(phone)
            with(csrf())
        }.andExpect { status { isNoContent() } }
        fakePush.gone = true
        send(room.id, owner, "로그아웃 뒤")
        assertThat(fakePush.next()).isEqualTo("laptop" to PushMessage(room.id, "가족", "방장: 로그아웃 뒤"))
        fakePush.gone = false

        // 푸시 서비스가 없어진 구독이라고 하면 지운다. 다시 켜면 온다
        Thread.sleep(200)
        send(room.id, owner, "구독 없음")
        subscribe(laptop, "laptop-2")
        send(room.id, owner, "다시 켬")
        assertThat(generateSequence { fakePush.sent.poll(2, TimeUnit.SECONDS) }.map { it.first }.toSet()).containsExactly("laptop-2")

        leaveRoomUseCase.leave(room.id, friend)
        send(room.id, owner, "나간 뒤")
        assertThat(fakePush.sent.poll(1, TimeUnit.SECONDS)).isNull()
    }

    // 끝없이 늘어나면 밀린 알림을 버리지 못하고 서버 전체가 느려진다
    @Test
    fun dropsNotificationsInsteadOfGrowingWithoutLimit() {
        assertThat(taskExecutor.maxPoolSize).isEqualTo(taskExecutor.corePoolSize)
        assertThat(taskExecutor.queueCapacity).isEqualTo(1_000)
    }

    @Test
    fun needsLoginAndKnownPushService() {
        mockMvc.get("/api/push/key").andExpect { status { isUnauthorized() } }
        testMembers.signUp("친구", friendEmail)
        val session = login()
        mockMvc.get("/api/push/key") { cookie(session) }.andExpect { jsonPath("$.publicKey") { value("key") } }
        subscribe(session, "a", host = "169.254.169.254", expected = 400)
    }

    private fun send(roomId: UUID, sender: UUID, text: String) = sendMessageUseCase.send(SendMessageCommand(roomId, sender, text))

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
