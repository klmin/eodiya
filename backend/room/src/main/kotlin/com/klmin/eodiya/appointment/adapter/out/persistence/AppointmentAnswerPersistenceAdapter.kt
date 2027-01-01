package com.klmin.eodiya.appointment.adapter.out.persistence

import com.klmin.eodiya.appointment.application.port.out.AppointmentAnswerPort
import com.klmin.eodiya.common.jooq.tables.references.APPOINTMENT_ANSWERS
import org.jooq.DSLContext
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class AppointmentAnswerPersistenceAdapter(private val repository: AppointmentAnswerJpaRepository, private val dsl: DSLContext) : AppointmentAnswerPort {

    override fun findAll(roomId: UUID): Map<UUID, Boolean> = with(APPOINTMENT_ANSWERS) {
        dsl.select(MEMBER_ID, GOING).from(this).where(ROOM_ID.eq(roomId)).associate { it[MEMBER_ID]!! to it[GOING]!! }
    }

    override fun save(roomId: UUID, memberId: UUID, going: Boolean): Boolean = repository.saveIfChanged(roomId, memberId, going) > 0

    override fun clear(roomId: UUID) = repository.deleteByRoom(roomId)
}
