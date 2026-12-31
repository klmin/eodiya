package com.klmin.eodiya.report.application.port.`in`

import com.klmin.eodiya.report.domain.ReportReason
import java.util.UUID

interface ReportUseCase {
    /** 운영자에게 신고한다. 상대에게는 알리지 않는다. 신고를 받을 곳을 정하지 않았으면 UnavailableException. */
    fun report(command: ReportCommand)
}

data class ReportCommand(val roomId: UUID, val reporterId: UUID, val target: ReportTarget, val reason: ReportReason, val detail: String) {
    override fun toString() = "ReportCommand(roomId=$roomId)"
}

sealed interface ReportTarget {
    /** 지금 방에 있는 사람. */
    data class Participant(val memberId: UUID) : ReportTarget

    /** 내가 내용을 볼 수 있는 메시지. 보낸 사람이 방을 나갔어도 된다. */
    data class Message(val seq: Long) : ReportTarget
}
