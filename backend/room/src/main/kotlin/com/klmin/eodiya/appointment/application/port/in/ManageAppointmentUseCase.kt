package com.klmin.eodiya.appointment.application.port.`in`

import com.klmin.eodiya.appointment.domain.Appointment
import com.klmin.eodiya.appointment.domain.Repeat
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** 방에 있는 사람이면 누구나 정하고 바꾸고 취소한다. 참여자가 아니면 RoomNotFoundException. */
interface ManageAppointmentUseCase {
    /** 정한 것이 없거나 끝났으면 null. */
    fun get(roomId: UUID, memberId: UUID): AppointmentResult?

    /** 이미 있으면 바꾸고 답을 새로 받는다. 달라진 것이 있을 때만 방에 말을 남긴다. */
    fun set(command: SetAppointmentCommand)

    fun cancel(roomId: UUID, memberId: UUID)

    /** 되풀이하는 약속의 이번 것만 건너뛴다. 마지막이면 약속이 없어진다. 되풀이하지 않거나, 그사이 바뀌었거나 없어졌으면 ConflictException. */
    fun skip(command: SkipAppointmentCommand)

    /** 되풀이하는 약속의 이번 것만 시각을 옮기고 답을 새로 받는다. 다음 것은 원래 시각이다. ConflictException 은 skip 과 같다. */
    fun move(command: MoveAppointmentCommand)

    /** 가는지 답한다. 그사이 약속이 바뀌었거나 없어졌으면 ConflictException. */
    fun answer(command: AnswerAppointmentCommand)
}

/** answers 는 지금 방에 있고 답한 사람마다 가는지. */
data class AppointmentResult(val roomName: String, val appointment: Appointment, val answers: Map<UUID, Boolean>)

/** place 와 startsAt 은 답한 사람이 본 약속이다. 바뀐 약속에 답한 것이 되지 않게 비교한다. */
data class AnswerAppointmentCommand(val roomId: UUID, val memberId: UUID, val place: String, val startsAt: Instant, val going: Boolean) {
    override fun toString() = "AnswerAppointmentCommand(roomId=$roomId)"
}

/** startsAt 은 건너뛰려고 본 약속의 시각이다. 둘이 같이 눌러도 한 번만 건너뛴다. */
data class SkipAppointmentCommand(val roomId: UUID, val memberId: UUID, val startsAt: Instant)

/** startsAt 은 옮기려고 본 약속의 시각이다. */
data class MoveAppointmentCommand(val roomId: UUID, val memberId: UUID, val startsAt: Instant, val to: Instant)

/** timeZone 은 방에 남기는 말에 시각을 적고 되풀이하는 날을 세는 데 쓴다. 예) Asia/Seoul. until 은 되풀이하는 마지막 날이다. */
data class SetAppointmentCommand(val roomId: UUID, val memberId: UUID, val place: String, val startsAt: Instant, val repeat: Repeat?, val timeZone: String, val until: LocalDate? = null) {
    override fun toString() = "SetAppointmentCommand(roomId=$roomId)"
}
