package com.klmin.eodiya.appointment.adapter.out.persistence

import com.klmin.eodiya.appointment.application.port.out.AppointmentAnswerPort
import com.klmin.eodiya.common.jooq.tables.references.APPOINTMENT_ANSWERS
import org.jooq.DSLContext
import org.jooq.impl.DSL.excluded
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class AppointmentAnswerPersistenceAdapter(private val dsl: DSLContext) : AppointmentAnswerPort {

    override fun findAll(roomId: UUID): Map<UUID, Boolean> = with(APPOINTMENT_ANSWERS) {
        dsl.select(MEMBER_ID, GOING).from(this).where(ROOM_ID.eq(roomId)).associate { it[MEMBER_ID]!! to it[GOING]!! }
    }

    override fun save(roomId: UUID, memberId: UUID, going: Boolean): Boolean = with(APPOINTMENT_ANSWERS) {
        dsl.insertInto(this, ROOM_ID, MEMBER_ID, GOING).values(roomId, memberId, going)
            .onConflict(ROOM_ID, MEMBER_ID).doUpdate().set(GOING, excluded(GOING)).where(GOING.ne(excluded(GOING)))
            .execute() > 0
    }

    override fun clear(roomId: UUID) {
        with(APPOINTMENT_ANSWERS) { dsl.deleteFrom(this).where(ROOM_ID.eq(roomId)).execute() }
    }
}
