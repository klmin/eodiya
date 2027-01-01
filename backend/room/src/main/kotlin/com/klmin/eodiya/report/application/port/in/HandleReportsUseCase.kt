package com.klmin.eodiya.report.application.port.`in`

import com.klmin.eodiya.report.domain.ReportEntry
import java.util.UUID

/** 운영자가 신고를 보고 처리한다 (ADR 0047). 운영자인지는 부르는 쪽이 확인한다. */
interface HandleReportsUseCase {
    /** 아직 처리하지 않은 신고를 오래된 것부터. cursor 는 앞 페이지의 nextCursor 이고, null 이면 처음부터. */
    fun list(cursor: UUID?, size: Int = 20): ReportListResult

    /** 신고된 사진. 없으면 ReportNotFoundException. */
    fun viewPhoto(reportId: UUID): ByteArray

    /** 신고된 메시지를 모두에게서 지운다. 신고는 남는다. */
    fun removeMessage(reportId: UUID)

    /** 처리를 마친 신고를 지운다. 이미 없으면 그대로다. */
    fun close(reportId: UUID)

    /** 처리하지 않았어도 오래된 것은 지운다. 지운 수를 준다. */
    fun forgetOld(): Int
}

data class ReportListResult(val reports: List<ReportEntry>, val nextCursor: UUID?)
