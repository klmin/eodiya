package com.klmin.eodiya.push.adapter.`in`.kafka

import com.klmin.eodiya.common.event.readEvent
import com.klmin.eodiya.push.application.port.`in`.RemindAppointmentCommand
import com.klmin.eodiya.push.application.port.`in`.RemindAppointmentUseCase
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.util.UUID

@Component
class AppointmentSoonListener(private val remindAppointmentUseCase: RemindAppointmentUseCase, private val jsonMapper: JsonMapper) {

    // 메시지가 밀려 있어도 늦지 않게 그룹을 나눈다
    @KafkaListener(topics = ["eodiya.appointment"], groupId = "push-appointment")
    fun on(record: ConsumerRecord<String, String>) {
        val event = record.readEvent<AppointmentSoon>("appointment-soon.v1", jsonMapper) ?: return
        remindAppointmentUseCase.remind(with(event) { RemindAppointmentCommand(roomId, roomName, place, startsAt, recipientIds) })
    }

    private class AppointmentSoon(
        val roomId: UUID,
        val roomName: String,
        val place: String,
        val startsAt: Instant,
        val recipientIds: List<UUID>,
    )
}
