package com.klmin.eodiya.room.adapter.out.event

import com.klmin.eodiya.common.outbox.Outbox
import com.klmin.eodiya.room.application.port.out.PublishRoomEventPort
import com.klmin.eodiya.room.domain.Participant
import org.apache.kafka.common.config.TopicConfig
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** 형식은 events/ 의 participant-joined.v1, participants-left.v1, room-renamed.v1, room-owner-changed.v1, visibility-changed.v1 */
@Component
internal class RoomEventAdapter(private val outbox: Outbox) : PublishRoomEventPort {

    override fun joined(roomId: UUID, memberId: UUID) = outbox.append(CHANNEL, roomId, "participant-joined.v1", ParticipantJoined(roomId, memberId))

    override fun left(roomId: UUID, participants: List<Participant>) = outbox.append(CHANNEL, roomId, "participants-left.v1", ParticipantsLeft(roomId, participants.map { Left(it.memberId, it.joinedAt) }))

    // 이름은 싣지 않는다. 받는 쪽이 지금의 이름을 묻는다
    override fun renamed(roomId: UUID) = outbox.append(CHANNEL, roomId, "room-renamed.v1", RoomRenamed(roomId))

    // 새 방장도 싣지 않는다. 받는 쪽이 지금의 방장을 묻는다
    override fun ownerChanged(roomId: UUID) = outbox.append(CHANNEL, roomId, "room-owner-changed.v1", RoomOwnerChanged(roomId))

    // 누가 누구를 차단했는지는 싣지 않는다
    override fun visibilityChanged(roomId: UUID) = outbox.append(CHANNEL, roomId, "visibility-changed.v1", VisibilityChanged(roomId))

    private data class RoomRenamed(val roomId: UUID)

    private data class RoomOwnerChanged(val roomId: UUID)

    private data class VisibilityChanged(val roomId: UUID)

    private data class ParticipantJoined(val roomId: UUID, val memberId: UUID)

    private data class ParticipantsLeft(val roomId: UUID, val participants: List<Left>)

    private data class Left(val memberId: UUID, val joinedAt: Instant)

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
