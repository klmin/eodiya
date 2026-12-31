package com.klmin.eodiya.report.adapter.out.persistence

import com.klmin.eodiya.report.application.port.out.ReportPort
import com.klmin.eodiya.report.domain.Person
import com.klmin.eodiya.report.domain.Report
import com.klmin.eodiya.report.domain.ReportedMessage
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class ReportPersistenceAdapter(private val repository: ReportJpaRepository) : ReportPort {

    override fun save(report: Report) {
        repository.save(
            with(report) {
                ReportJpaEntity(id, roomId, reporter.memberId, reporter.nickname, reported.memberId, reported.nickname, reason, detail, reportedAt, message?.seq, message?.text, message?.sentAt, message?.photo)
            },
        )
    }

    override fun findNextForUpdate(): Report? = repository.findNextForUpdate()?.toDomain()

    override fun delete(id: UUID) = repository.deleteById(id)

    private fun ReportJpaEntity.toDomain() = Report.restore(
        id,
        roomId,
        Person(reporterId, reporterNickname),
        Person(reportedId, reportedNickname),
        reason,
        detail,
        reportedAt,
        messageSeq?.let { ReportedMessage(it, messageText!!, messageSentAt!!, photo) },
    )
}
