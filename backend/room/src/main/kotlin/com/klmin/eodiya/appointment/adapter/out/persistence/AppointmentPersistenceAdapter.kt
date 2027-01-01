package com.klmin.eodiya.appointment.adapter.out.persistence

import com.klmin.eodiya.appointment.application.port.out.AppointmentPort
import com.klmin.eodiya.appointment.domain.Appointment
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

@Component
internal class AppointmentPersistenceAdapter(private val repository: AppointmentJpaRepository) : AppointmentPort {

    override fun find(roomId: UUID): Appointment? = repository.findByIdOrNull(roomId)?.toDomain()

    override fun findForUpdate(roomId: UUID): Appointment? = repository.findByRoomForUpdate(roomId)?.toDomain()

    override fun findToRepeatForUpdate(startsUntil: Instant): Appointment? = repository.findToRepeatForUpdate(startsUntil)?.toDomain()

    override fun findToRemindForUpdate(startsUntil: Instant): Appointment? = repository.findToRemindForUpdate(startsUntil)?.toDomain()

    // 방마다 하나라 방 id 가 곧 id 다. 있으면 바꾸고 없으면 넣는다
    override fun save(appointment: Appointment) {
        repository.save(with(appointment) { AppointmentJpaEntity(roomId, place, startsAt, reminded, repeat, zone.id, localTime, until, movedFrom) })
    }

    override fun delete(roomId: UUID) = repository.deleteByRoom(roomId)

    override fun deleteOnceStartedUntil(startsUntil: Instant) = repository.deleteOnceStartedUntil(startsUntil)

    private fun AppointmentJpaEntity.toDomain(): Appointment {
        val zone = ZoneId.of(timeZone)
        // 되풀이가 생기기 전에 정한 것은 시각이 따로 없다
        return Appointment.restore(roomId, place, startsAt, reminded, repeat, zone, localTime ?: startsAt.atZone(zone).toLocalTime(), until, movedFrom)
    }
}
