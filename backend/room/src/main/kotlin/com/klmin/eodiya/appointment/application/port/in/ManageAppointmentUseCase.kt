package com.klmin.eodiya.appointment.application.port.`in`

import com.klmin.eodiya.appointment.domain.Appointment
import java.time.Instant
import java.util.UUID

/** 방에 있는 사람이면 누구나 정하고 바꾸고 취소한다. 참여자가 아니면 RoomNotFoundException. */
interface ManageAppointmentUseCase {
    /** 정한 것이 없거나 끝났으면 null. */
    fun get(roomId: UUID, memberId: UUID): Appointment?

    /** 이미 있으면 바꾼다. 달라진 것이 있을 때만 방에 말을 남긴다. */
    fun set(command: SetAppointmentCommand)

    fun cancel(roomId: UUID, memberId: UUID)
}

/** timeZone 은 방에 남기는 말에 시각을 적는 데 쓴다. 예) Asia/Seoul */
data class SetAppointmentCommand(val roomId: UUID, val memberId: UUID, val place: String, val startsAt: Instant, val timeZone: String) {
    override fun toString() = "SetAppointmentCommand(roomId=$roomId)"
}
