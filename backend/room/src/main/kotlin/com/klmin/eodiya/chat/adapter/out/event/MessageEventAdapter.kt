package com.klmin.eodiya.chat.adapter.out.event

import com.klmin.eodiya.chat.application.port.out.PublishMessagePort
import com.klmin.eodiya.chat.domain.ChatMessage
import com.klmin.eodiya.common.outbox.Outbox
import org.apache.kafka.common.config.TopicConfig
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID

/** 형식은 events/message-sent.v1.json, events/message-deleted.v1.json, events/reactions-changed.v1.json, events/messages-read.v1.json */
@Component
internal class MessageEventAdapter(private val outbox: Outbox) : PublishMessagePort {

    override fun publish(message: ChatMessage, roomName: String, senderNickname: String, recipientIds: List<UUID>, mentionedIds: Set<UUID>) = with(message) {
        outbox.append(CHANNEL, roomId, "message-sent.v1", MessageSentEvent(roomId, roomName, seq, senderId, senderNickname, recipientIds, mentionedIds, preview()))
    }

    override fun publishDeleted(message: ChatMessage) = outbox.append(CHANNEL, message.roomId, "message-deleted.v1", MessageDeletedEvent(message.roomId, message.seq))

    override fun publishReactionsChanged(roomId: UUID) = outbox.append(CHANNEL, roomId, "reactions-changed.v1", ReactionsChangedEvent(roomId))

    // 누가 어디까지 읽었는지는 싣지 않는다. 받는 쪽이 지금의 값을 묻는다
    override fun publishRead(roomId: UUID) = outbox.append(CHANNEL, roomId, "messages-read.v1", MessagesReadEvent(roomId))

    // 알림에 쓰는 만큼만 밖으로 보낸다. 이모지 가운데가 잘리면 깨진 글자가 남으므로 뺀다
    private fun ChatMessage.preview() = text.take(PREVIEW_LENGTH).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }

    private data class MessageSentEvent(
        val roomId: UUID,
        val roomName: String,
        val seq: Long,
        val senderId: UUID,
        val senderNickname: String,
        val recipientIds: List<UUID>,
        val mentionedIds: Set<UUID>,
        val preview: String,
    ) {
        override fun toString() = "MessageSentEvent(roomId=$roomId, seq=$seq)"
    }

    private data class MessageDeletedEvent(val roomId: UUID, val seq: Long)

    private data class ReactionsChangedEvent(val roomId: UUID)

    private data class MessagesReadEvent(val roomId: UUID)

    private companion object {
        const val CHANNEL = "chat"
        const val PREVIEW_LENGTH = 100
    }
}

@Configuration(proxyBeanMethods = false)
internal class ChatTopicConfig {

    // 대화 내용이 들어 있어 오래 두지 않는다. 쓰고 있는 세그먼트는 지워지지 않으므로 세그먼트도 짧게 끊는다
    @Bean
    fun chatTopic() = TopicBuilder.name("eodiya.chat")
        .partitions(3)
        .config(TopicConfig.RETENTION_MS_CONFIG, Duration.ofHours(1).toMillis().toString())
        .config(TopicConfig.SEGMENT_MS_CONFIG, Duration.ofMinutes(10).toMillis().toString())
        .build()
}
