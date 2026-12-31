package com.klmin.eodiya.appointment.application.port.out

import com.klmin.eodiya.appointment.domain.Appointment
import java.time.Instant
import java.util.UUID

interface AppointmentPort {
    fun find(roomId: UUID): Appointment?

    /** 이 시각까지 시작하고 아직 알리지 않은 것 하나를 잠그고 읽는다. 다른 서버가 잡은 것은 건너뛴다. */
    fun findToRemindForUpdate(startsUntil: Instant): Appointment?

    /** 방에 이미 있으면 바꾼다. */
    fun save(appointment: Appointment)

    fun delete(roomId: UUID)

    fun deleteStartedUntil(startsUntil: Instant)
}
