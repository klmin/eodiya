package com.klmin.eodiya.push.application.service

import com.klmin.eodiya.push.application.port.`in`.ManagePushUseCase
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageCommand
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageUseCase
import com.klmin.eodiya.push.application.port.out.PushSubscriptionPort
import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@Service
class PushService(
    private val subscriptionPort: PushSubscriptionPort,
    private val sendPushPort: SendPushPort,
    private val clock: Clock,
) : ManagePushUseCase,
    NotifyMessageUseCase {

    override fun getPublicKey(): String? = sendPushPort.publicKey

    @Transactional
    override fun subscribe(memberId: UUID, loginId: String, subscription: PushSubscription) = subscriptionPort.save(loginId, memberId, subscription, clock.instant() + LOGIN_LIFETIME)

    override fun unsubscribe(loginId: String) = subscriptionPort.remove(loginId)

    @Transactional
    override fun loginsEnded(memberId: UUID, loginIds: List<String>) {
        val now = clock.instant()
        loginIds.sorted().forEach { subscriptionPort.close(it, memberId, now + LATE_REQUEST) }
        subscriptionPort.removeExpired(now)
    }

    override fun notify(command: NotifyMessageCommand) {
        if (sendPushPort.publicKey == null) return
        val push = PushMessage(command.roomId, command.roomName, "${command.senderNickname}: ${command.preview}")
        val sends = command.recipientIds
            .flatMap { subscriptionPort.findByMember(it, clock.instant()).entries }
            .distinctBy { it.value.endpoint }
            .map { (loginId, subscription) ->
                Callable { if (!sendPushPort.send(subscription, push)) subscriptionPort.remove(loginId, subscription) }
            }
        // 한꺼번에 보내, 느린 기기가 있어도 다음 메시지의 알림이 그만큼만 기다린다
        Executors.newVirtualThreadPerTaskExecutor().use { executor -> executor.invokeAll(sends).forEach { it.get() } }
    }

    private companion object {
        /** 로그인 세션도 마지막으로 쓴 뒤 이만큼 유지된다 (core 의 spring.session.timeout). */
        val LOGIN_LIFETIME: Duration = Duration.ofDays(14)

        /** 신원 토큰의 유효 시간(1분)보다 넉넉하게. */
        val LATE_REQUEST: Duration = Duration.ofHours(1)
    }
}
