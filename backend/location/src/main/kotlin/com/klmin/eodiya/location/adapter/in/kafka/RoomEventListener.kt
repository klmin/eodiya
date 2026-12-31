package com.klmin.eodiya.location.adapter.`in`.kafka

import com.klmin.eodiya.common.config.KafkaConfig
import com.klmin.eodiya.common.event.readEvent
import com.klmin.eodiya.location.application.port.`in`.HandleRoomChangeUseCase
import com.klmin.eodiya.location.domain.Participant
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@Component
class RoomEventListener(private val handleRoomChangeUseCase: HandleRoomChangeUseCase, private val jsonMapper: JsonMapper) {

    // 놓치면 나간 사람의 공유가 남으므로 될 때까지 다시 한다
    @KafkaListener(topics = ["eodiya.room"], groupId = "location", containerFactory = KafkaConfig.UNTIL_DONE)
    fun onRoom(record: ConsumerRecord<String, String>) {
        record.readEvent<Changed>("participant-joined.v1", jsonMapper)?.let { handleRoomChangeUseCase.changed(it.roomId) }
        record.readEvent<Changed>("room-renamed.v1", jsonMapper)?.let { handleRoomChangeUseCase.changed(it.roomId) }
        record.readEvent<Changed>("room-owner-changed.v1", jsonMapper)?.let { handleRoomChangeUseCase.changed(it.roomId) }
        record.readEvent<Changed>("visibility-changed.v1", jsonMapper)?.let { handleRoomChangeUseCase.changed(it.roomId) }
        record.readEvent<Left>("participants-left.v1", jsonMapper)?.let { handleRoomChangeUseCase.left(it.roomId, it.participants) }
    }

    // 새 메시지가 왔거나 지웠거나 읽었거나 반응이 바뀌었다는 신호만 화면에 보낸다. 내용은 채팅 API 로 읽는다
    @KafkaListener(topics = ["eodiya.chat"], groupId = "location-chat")
    fun onChat(record: ConsumerRecord<String, String>) {
        record.readEvent<Changed>("message-sent.v1", jsonMapper)?.let { handleRoomChangeUseCase.changed(it.roomId) }
        record.readEvent<Changed>("message-deleted.v1", jsonMapper)?.let { handleRoomChangeUseCase.changed(it.roomId) }
        record.readEvent<Changed>("reactions-changed.v1", jsonMapper)?.let { handleRoomChangeUseCase.changed(it.roomId) }
        record.readEvent<Changed>("messages-read.v1", jsonMapper)?.let { handleRoomChangeUseCase.changed(it.roomId) }
    }

    private class Changed(val roomId: UUID)

    private class Left(val roomId: UUID, val participants: List<Participant>)
}
