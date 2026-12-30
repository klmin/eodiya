package com.klmin.eodiya.push.application.service

import com.klmin.eodiya.push.application.port.`in`.ManagePushUseCase
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageCommand
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageUseCase
import com.klmin.eodiya.push.application.port.out.PushSubscriptionPort
import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import org.springframework.stereotype.Service
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@Service
class PushService(
    private val subscriptionPort: PushSubscriptionPort,
    private val sendPushPort: SendPushPort,
) : ManagePushUseCase,
    NotifyMessageUseCase {

    override fun getPublicKey(): String? = sendPushPort.publicKey

    override fun subscribe(loginSessionId: String, subscription: PushSubscription) = subscriptionPort.save(loginSessionId, subscription)

    override fun unsubscribe(loginSessionId: String) = subscriptionPort.remove(loginSessionId)

    override fun notify(command: NotifyMessageCommand) {
        if (sendPushPort.publicKey == null) return
        val push = PushMessage(command.roomId, command.roomName, "${command.senderNickname}: ${command.preview}")
        val sends = command.recipientIds
            .flatMap { subscriptionPort.findByMember(it).entries }
            .distinctBy { it.value.endpoint }
            .map { (loginSessionId, subscription) ->
                Callable { if (!sendPushPort.send(subscription, push)) subscriptionPort.remove(loginSessionId, subscription) }
            }
        // 한꺼번에 보내, 느린 기기가 있어도 다음 메시지의 알림이 그만큼만 기다린다
        Executors.newVirtualThreadPerTaskExecutor().use { executor -> executor.invokeAll(sends).forEach { it.get() } }
    }
}
