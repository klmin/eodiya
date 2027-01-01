package com.klmin.eodiya.report.application.service

import com.klmin.eodiya.chat.application.port.`in`.RemoveMessageUseCase
import com.klmin.eodiya.report.application.ReportNotFoundException
import com.klmin.eodiya.report.application.ReportedMessageNotFoundException
import com.klmin.eodiya.report.application.port.`in`.HandleReportsUseCase
import com.klmin.eodiya.report.application.port.`in`.ReportListResult
import com.klmin.eodiya.report.application.port.out.ReportPort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.util.UUID

@Service
@Transactional(readOnly = true)
class ReportDeskService(private val reportPort: ReportPort, private val removeMessageUseCase: RemoveMessageUseCase, private val clock: Clock) : HandleReportsUseCase {

    override fun list(cursor: UUID?, size: Int): ReportListResult {
        // 한 개 더 읽어서 다음 페이지가 있는지 본다
        val found = reportPort.findAll(cursor, size + 1)
        val page = found.take(size)
        return ReportListResult(page, page.lastOrNull()?.id?.takeIf { found.size > size })
    }

    override fun viewPhoto(reportId: UUID): ByteArray = find(reportId).message?.photo ?: throw ReportedMessageNotFoundException()

    @Transactional
    override fun removeMessage(reportId: UUID) {
        val report = find(reportId)
        removeMessageUseCase.remove(report.roomId, report.message?.seq ?: throw ReportedMessageNotFoundException())
    }

    @Transactional
    override fun close(reportId: UUID) = reportPort.delete(reportId)

    @Transactional
    override fun forgetOld(): Int = reportPort.deleteMailedBefore(clock.instant() - KEPT_FOR)

    private fun find(reportId: UUID) = reportPort.find(reportId) ?: throw ReportNotFoundException()

    private companion object {
        val KEPT_FOR: Duration = Duration.ofDays(30)
    }
}
