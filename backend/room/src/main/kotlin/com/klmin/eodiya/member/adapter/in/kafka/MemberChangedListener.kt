package com.klmin.eodiya.member.adapter.`in`.kafka

import com.klmin.eodiya.common.config.KafkaConfig
import com.klmin.eodiya.common.event.readEvent
import com.klmin.eodiya.member.application.port.`in`.FollowMembersUseCase
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@Component
class MemberChangedListener(private val followMembersUseCase: FollowMembersUseCase, private val jsonMapper: JsonMapper) {

    // 놓치면 탈퇴한 사람이 방에 남으므로 될 때까지 다시 한다
    @KafkaListener(topics = ["eodiya.member"], groupId = "room", containerFactory = KafkaConfig.UNTIL_DONE)
    fun on(record: ConsumerRecord<String, String>) {
        record.readEvent<Saved>("member-saved.v1", jsonMapper)?.let { followMembersUseCase.saved(it.memberId, it.nickname) }
        record.readEvent<Withdrawn>("member-withdrawn.v1", jsonMapper)?.let { followMembersUseCase.withdrawn(it.memberId) }
    }

    private class Saved(val memberId: UUID, val nickname: String)

    private class Withdrawn(val memberId: UUID)
}
