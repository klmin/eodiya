package com.klmin.eodiya.appointment.adapter.out.event

import com.klmin.eodiya.appointment.application.port.out.PublishAppointmentPort
import com.klmin.eodiya.appointment.domain.Appointment
import com.klmin.eodiya.common.outbox.Outbox
import org.apache.kafka.common.config.TopicConfig
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** 형식은 events/appointment-soon.v1.json */
@Component
internal class AppointmentEventAdapter(private val outbox: Outbox) : PublishAppointmentPort {

    override fun soon(appointment: Appointment, roomName: String, recipientIds: List<UUID>) = with(appointment) {
        outbox.append(CHANNEL, roomId, "appointment-soon.v1", AppointmentSoon(roomId, roomName, place, startsAt, recipientIds))
    }

    private data class AppointmentSoon(val roomId: UUID, val roomName: String, val place: String, val startsAt: Instant, val recipientIds: List<UUID>) {
        override fun toString() = "AppointmentSoon(roomId=$roomId)"
    }

    private companion object {
        const val CHANNEL = "appointment"
    }
}

@Configuration(proxyBeanMethods = false)
internal class AppointmentTopicConfig {

    // 시작하고 나면 쓸모가 없고 만날 곳이 들어 있어 오래 두지 않는다
    @Bean
    fun appointmentTopic() = TopicBuilder.name("eodiya.appointment")
        .partitions(3)
        .config(TopicConfig.RETENTION_MS_CONFIG, Duration.ofHours(1).toMillis().toString())
        .config(TopicConfig.SEGMENT_MS_CONFIG, Duration.ofMinutes(10).toMillis().toString())
        .build()
}
