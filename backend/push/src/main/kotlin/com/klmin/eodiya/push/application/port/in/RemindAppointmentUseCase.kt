package com.klmin.eodiya.push.application.port.`in`

import java.time.Instant
import java.util.UUID

interface RemindAppointmentUseCase {
    /** 받을 사람이 지금 로그인해 둔 기기에 약속이 다가온다고 알린다. 이미 시작했으면 알리지 않는다. */
    fun remind(command: RemindAppointmentCommand)
}

data class RemindAppointmentCommand(
    val roomId: UUID,
    val roomName: String,
    val place: String,
    val startsAt: Instant,
    val recipientIds: List<UUID>,
) {
    override fun toString() = "RemindAppointmentCommand(roomId=$roomId)"
}
