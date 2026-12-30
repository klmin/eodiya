package com.klmin.eodiya.room.adapter.out.event

import com.klmin.eodiya.common.outbox.Outbox
import com.klmin.eodiya.room.application.port.out.PublishRoomEventPort
import org.apache.kafka.common.config.TopicConfig
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID

/** 형식은 events/participant-joined.v1.json, events/participants-left.v1.json */
@Component
internal class RoomEventAdapter(private val outbox: Outbox) : PublishRoomEventPort {

    override fun joined(roomId: UUID, memberId: UUID) = outbox.append(CHANNEL, roomId, "participant-joined.v1", ParticipantJoined(roomId, memberId))

    override fun left(roomId: UUID, memberIds: List<UUID>) = outbox.append(CHANNEL, roomId, "participants-left.v1", ParticipantsLeft(roomId, memberIds))

    private data class ParticipantJoined(val roomId: UUID, val memberId: UUID)

    private data class ParticipantsLeft(val roomId: UUID, val memberIds: List<UUID>)

    private companion object {
        const val CHANNEL = "room"
    }
}

@Configuration(proxyBeanMethods = false)
internal class RoomTopicConfig {

    @Bean
    fun roomTopic() = TopicBuilder.name("eodiya.room")
        .partitions(3)
        .config(TopicConfig.RETENTION_MS_CONFIG, Duration.ofDays(7).toMillis().toString())
        .build()
}
