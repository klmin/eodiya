package com.klmin.eodiya.appointment.application.port.out

import com.klmin.eodiya.appointment.domain.Appointment
import java.time.Instant
import java.util.UUID

interface AppointmentPort {
    fun find(roomId: UUID): Appointment?

    /** 바꾸려고 읽는다. 스케줄러가 다음 것으로 넘기는 것과 겹치지 않는다. */
    fun findForUpdate(roomId: UUID): Appointment?

    /** 이 시각까지 시작한 되풀이하는 것 하나를 잠그고 읽는다. 다른 서버가 잡은 것은 건너뛴다. */
    fun findToRepeatForUpdate(startsUntil: Instant): Appointment?

    /** 이 시각까지 시작하고 아직 알리지 않은 것 하나를 잠그고 읽는다. 다른 서버가 잡은 것은 건너뛴다. */
    fun findToRemindForUpdate(startsUntil: Instant): Appointment?

    /** 방에 이미 있으면 바꾼다. */
    fun save(appointment: Appointment)

    fun delete(roomId: UUID)

    /** 되풀이하지 않는 것만 지운다. */
    fun deleteOnceStartedUntil(startsUntil: Instant)
}
