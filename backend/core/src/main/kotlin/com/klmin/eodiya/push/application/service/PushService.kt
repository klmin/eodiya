package com.klmin.eodiya.push.application.service

import com.klmin.eodiya.chat.domain.MessageSent
import com.klmin.eodiya.common.error.NotFoundException
import com.klmin.eodiya.push.application.port.`in`.ManagePushUseCase
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageUseCase
import com.klmin.eodiya.push.application.port.out.PushSubscriptionPort
import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import org.springframework.stereotype.Service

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

    override fun messageSent(message: MessageSent) {
        if (sendPushPort.publicKey == null) return
        val (room, nicknames) = try {
            getRoomUseCase.getRoom(message.roomId, message.senderId)
        } catch (_: NotFoundException) {
            return // 보낸 직후 방을 나갔거나 방이 없어졌다
        }
        val push = PushMessage(room.id, room.name, "${nicknames.getValue(message.senderId)}: ${message.text.take(BODY_LENGTH)}")
        // 따로 실행되므로 그사이 들어온 사람이 있을 수 있다. 대화 화면과 같이 들어온 뒤의 메시지만 알린다
        room.participants.filter { it.memberId != message.senderId && it.joinedSeq < message.seq }
            .flatMap { subscriptionPort.findByMember(it.memberId).entries }
            .distinctBy { it.value.endpoint }
            .forEach { (loginSessionId, subscription) ->
                if (!sendPushPort.send(subscription, push)) subscriptionPort.remove(loginSessionId, subscription)
            }
    }

    private companion object {
        const val BODY_LENGTH = 100
    }
}
