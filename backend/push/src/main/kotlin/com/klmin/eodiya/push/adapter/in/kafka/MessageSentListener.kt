package com.klmin.eodiya.push.adapter.`in`.kafka

import com.klmin.eodiya.common.event.readEvent
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageCommand
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageUseCase
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

/** 같은 이벤트가 두 번 오면 알림도 두 번 가지만, 기기에서 같은 방의 알림은 하나로 합쳐진다. */
@Component
class MessageSentListener(private val notifyMessageUseCase: NotifyMessageUseCase, private val jsonMapper: JsonMapper) {

    @KafkaListener(topics = ["eodiya.chat"], groupId = "push")
    fun on(record: ConsumerRecord<String, String>) {
        val event = record.readEvent<MessageSent>("message-sent.v1", jsonMapper) ?: return
        notifyMessageUseCase.notify(with(event) { NotifyMessageCommand(roomId, roomName, senderNickname, preview, recipientIds, mentionedIds) })
    }

    private class MessageSent(
        val roomId: UUID,
        val roomName: String,
        val senderNickname: String,
        val preview: String,
        val recipientIds: List<UUID>,
        /** room 이 아직 예전 버전이면 비어 있다. */
        val mentionedIds: List<UUID> = emptyList(),
    )
}
