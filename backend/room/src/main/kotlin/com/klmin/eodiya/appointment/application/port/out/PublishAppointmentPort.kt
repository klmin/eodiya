package com.klmin.eodiya.appointment.application.port.out

import com.klmin.eodiya.appointment.domain.Appointment
import java.util.UUID

interface PublishAppointmentPort {
    /** 곧 시작한다고 다른 서비스에 알린다. 알렸다고 저장하는 트랜잭션 안에서 부른다. */
    fun soon(appointment: Appointment, roomName: String, recipientIds: List<UUID>)
}
