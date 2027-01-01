package com.klmin.eodiya.report.application.port.out

import com.klmin.eodiya.report.domain.Report
import java.util.UUID

/** 아직 보내지 않은 신고. */
interface ReportPort {
    fun save(report: Report)

    /** 가장 오래된 것 하나를 잠그고 읽는다. 다른 서버가 잡은 것은 건너뛴다. */
    fun findNextForUpdate(): Report?

    fun delete(id: UUID)
}
