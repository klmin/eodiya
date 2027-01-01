package com.klmin.eodiya.report.application.port.out

import com.klmin.eodiya.report.domain.Report
import com.klmin.eodiya.report.domain.ReportEntry
import java.time.Instant
import java.util.UUID

/** 아직 처리하지 않은 신고. */
interface ReportPort {
    fun save(report: Report)

    /** 아직 메일로 보내지 않은 것 중 가장 오래된 것 하나를 잠그고 읽는다. 다른 서버가 잡은 것은 건너뛴다. */
    fun findNextForUpdate(): Report?

    fun markMailed(id: UUID, mailedAt: Instant)

    fun find(id: UUID): Report?

    /** 오래된 것부터, after 뒤의 것부터. 사진은 읽지 않는다. */
    fun findAll(after: UUID?, limit: Int): List<ReportEntry>

    /** 없으면 그대로다. */
    fun delete(id: UUID)

    /** 메일로 보낸 지 오래된 것을 지운다. 지운 수를 준다. */
    fun deleteMailedBefore(time: Instant): Int
}
