package com.klmin.eodiya.push.adapter.`in`.kafka

import com.klmin.eodiya.push.application.port.`in`.NotifyMessageCommand
import com.klmin.eodiya.push.application.port.`in`.NotifyMessageUseCase
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue
import java.util.UUID

/**
 * 같은 이벤트가 두 번 오면 알림도 두 번 가지만, 기기에서 같은 방의 알림은 하나로 합쳐진다.
 */
@Component
class MessageSentListener(private val notifyMessageUseCase: NotifyMessageUseCase, private val jsonMapper: JsonMapper) {

    @KafkaListener(topics = ["eodiya.chat"], groupId = "push")
    fun on(record: ConsumerRecord<String, String>) {
        if (record.header("eventType") != "message-sent.v1") return
        val event = try {
            jsonMapper.readValue<MessageSent>(record.value())
        } catch (e: JacksonException) {
            // 다시 읽어도 같으므로 건너뛴다. 예외 메시지에는 대화 내용이 들어 있을 수 있다
            log.error("unreadable event skipped: id={} {}", record.header("id"), e.javaClass.simpleName)
            return
        }
        notifyMessageUseCase.notify(with(event) { NotifyMessageCommand(roomId, roomName, senderNickname, preview, recipientIds) })
    }

    private fun ConsumerRecord<*, *>.header(name: String) = headers().lastHeader(name)?.value()?.decodeToString()

    /** events/message-sent.v1.json 에서 쓰는 것만 읽는다. */
    private class MessageSent(
        val roomId: UUID,
        val roomName: String,
        val senderNickname: String,
        val preview: String,
        val recipientIds: List<UUID>,
    )

    private companion object {
        private val log = LoggerFactory.getLogger(MessageSentListener::class.java)
    }
}
