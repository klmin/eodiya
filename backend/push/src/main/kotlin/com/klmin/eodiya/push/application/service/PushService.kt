package com.klmin.eodiya.push.application.service

import com.klmin.eodiya.push.application.port.`in`.ManagePushUseCase
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageCommand
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageUseCase
import com.klmin.eodiya.push.application.port.`in`.RemindAppointmentCommand
import com.klmin.eodiya.push.application.port.`in`.RemindAppointmentUseCase
import com.klmin.eodiya.push.application.port.out.PushSubscriptionPort
import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionOperations
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.roundToInt

@Service
class PushService(
    private val subscriptionPort: PushSubscriptionPort,
    private val sendPushPort: SendPushPort,
    private val transaction: TransactionOperations,
    private val clock: Clock,
) : ManagePushUseCase,
    NotifyMessageUseCase,
    RemindAppointmentUseCase {

    override fun getPublicKey(): String? = sendPushPort.publicKey

    @Transactional
    override fun subscribe(memberId: UUID, loginId: String, subscription: PushSubscription) = subscriptionPort.save(loginId, memberId, subscription, clock.instant() + LOGIN_LIFETIME)

    @Transactional
    override fun unsubscribe(loginId: String) = subscriptionPort.remove(loginId)

    @Transactional
    override fun loginsEnded(memberId: UUID, loginIds: List<String>) {
        val now = clock.instant()
        loginIds.sorted().forEach { subscriptionPort.close(it, memberId, now + LATE_REQUEST) }
        subscriptionPort.removeExpired(now)
    }

    override fun notify(command: NotifyMessageCommand) = with(command) {
        val usual = PushMessage(roomId, roomName, "$senderNickname: $preview")
        val mention = PushMessage(roomId, roomName, "📣 $senderNickname 님이 불렀어요: $preview", topic = topicOf("mention", roomId))
        // 부른 사람에게는 부른 알림만 보낸다
        send(recipientIds.associateWith { usual } + mentionedIds.associateWith { mention })
    }

    // 공유를 켜지는 않는다. 알림을 누르면 열리는 방에서 켤지 묻는다
    override fun remind(command: RemindAppointmentCommand) = with(command) {
        val left = Duration.between(clock.instant(), startsAt)
        if (left.isPositive) send(PushMessage(roomId, roomName, "📅 ${soonText(left)}: $place", validFor = left, topic = topicOf("appointment", roomId)).let { push -> recipientIds.associateWith { push } })
    }

    // 사람마다 고른 때가 달라 한두 시간 전에도 온다
    private fun soonText(left: Duration) = if (left > Duration.ofMinutes(45)) "약 ${(left.toMinutes() / 60.0).roundToInt()}시간 뒤 약속이에요" else "곧 약속이에요"

    // 같은 방의 새 메시지 알림이 약속과 부른 알림을 덮지 않게 따로 둔다
    private fun topicOf(kind: String, roomId: UUID) = UUID.nameUUIDFromBytes("$kind:$roomId".toByteArray())

    /** 받는 사람마다 보낼 알림. */
    private fun send(pushes: Map<UUID, PushMessage>) {
        if (sendPushPort.publicKey == null) return
        val sends = pushes
            .flatMap { (memberId, push) -> subscriptionPort.findByMember(memberId, clock.instant()).map { (loginId, subscription) -> Triple(loginId, subscription, push) } }
            .distinctBy { (_, subscription) -> subscription.endpoint }
            .map { (loginId, subscription, push) ->
                Callable { if (sendPushPort.send(subscription, push)) null else loginId to subscription }
            }
        // 한꺼번에 보내, 느린 기기가 있어도 다음 메시지의 알림이 그만큼만 기다린다
        val gone = Executors.newVirtualThreadPerTaskExecutor().use { executor -> executor.invokeAll(sends).mapNotNull { it.get() } }
        // 보내는 동안에는 DB 연결을 잡지 않는다
        if (gone.isNotEmpty()) transaction.executeWithoutResult { gone.forEach { (loginId, subscription) -> subscriptionPort.remove(loginId, subscription) } }
    }

    private companion object {
        /** 로그인도 길어야 이만큼 유지된다 (member 의 LoginSession.LIFETIME). */
        val LOGIN_LIFETIME: Duration = Duration.ofDays(7)

        /** 신원 토큰의 유효 시간(1분)보다 넉넉하게. */
        val LATE_REQUEST: Duration = Duration.ofHours(1)
    }
}
