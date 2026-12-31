package com.klmin.eodiya.appointment.application.port.out

import java.util.UUID

/** 약속에 가는지에 대한 답. 약속을 지우면 함께 지워진다. */
interface AppointmentAnswerPort {
    /** 답한 사람마다 가는지. */
    fun findAll(roomId: UUID): Map<UUID, Boolean>

    /** 이미 답했으면 바꾼다. 같은 답이면 false. */
    fun save(roomId: UUID, memberId: UUID, going: Boolean): Boolean

    fun clear(roomId: UUID)
}
