package com.klmin.eodiya.push.application.service

import com.klmin.eodiya.common.error.NotFoundException
import com.klmin.eodiya.push.application.port.`in`.ManagePushUseCase
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageUseCase
import com.klmin.eodiya.push.application.port.out.PushSubscriptionPort
import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PushService(
    private val getRoomUseCase: GetRoomUseCase,
    private val subscriptionPort: PushSubscriptionPort,
    private val sendPushPort: SendPushPort,
) : ManagePushUseCase,
    NotifyMessageUseCase {

    override fun getPublicKey(): String? = sendPushPort.publicKey

    override fun subscribe(loginSessionId: String, subscription: PushSubscription) = subscriptionPort.save(loginSessionId, subscription)

    override fun unsubscribe(loginSessionId: String) = subscriptionPort.remove(loginSessionId)

    override fun messageSent(roomId: UUID, senderId: UUID, text: String) {
        if (sendPushPort.publicKey == null) return
        val (room, nicknames) = try {
            getRoomUseCase.getRoom(roomId, senderId)
        } catch (_: NotFoundException) {
            return // 보낸 직후 방을 나갔거나 방이 없어졌다
        }
        val message = PushMessage(roomId, room.name, "${nicknames.getValue(senderId)}: ${text.take(BODY_LENGTH)}")
        room.participants.map { it.memberId }.filter { it != senderId }
            .flatMap { subscriptionPort.findByMember(it).entries }
            .distinctBy { it.value.endpoint }
            .forEach { (loginSessionId, subscription) ->
                if (!sendPushPort.send(subscription, message)) subscriptionPort.remove(loginSessionId)
            }
    }

    private companion object {
        const val BODY_LENGTH = 100
    }
}
