package com.klmin.eodiya.report.adapter.out.persistence

import com.klmin.eodiya.common.jooq.tables.references.REPORTS
import com.klmin.eodiya.report.application.port.out.ReportPort
import com.klmin.eodiya.report.domain.Person
import com.klmin.eodiya.report.domain.Report
import com.klmin.eodiya.report.domain.ReportEntry
import com.klmin.eodiya.report.domain.ReportReason
import com.klmin.eodiya.report.domain.ReportedMessage
import com.klmin.eodiya.report.domain.ReportedText
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

@Component
internal class ReportPersistenceAdapter(private val repository: ReportJpaRepository, private val dsl: DSLContext) : ReportPort {

    override fun save(report: Report) {
        repository.save(
            with(report) {
                ReportJpaEntity(id, roomId, reporter.memberId, reporter.nickname, reported.memberId, reported.nickname, reason, detail, reportedAt, message?.seq, message?.text, message?.sentAt, message?.photo)
            },
        )
    }

    override fun findNextForUpdate(): Report? = repository.findNextForUpdate()?.toDomain()

    override fun markMailed(id: UUID, mailedAt: Instant) = repository.markMailed(id, mailedAt)

    override fun find(id: UUID): Report? = repository.findByIdOrNull(id)?.toDomain()

    override fun findAll(after: UUID?, limit: Int): List<ReportEntry> = with(REPORTS) {
        val hasPhoto = DSL.field(PHOTO.isNotNull)
        dsl.select(ID, ROOM_ID, REPORTER_ID, REPORTER_NICKNAME, REPORTED_ID, REPORTED_NICKNAME, REASON, DETAIL, REPORTED_AT, MESSAGE_TEXT, MESSAGE_SENT_AT, hasPhoto)
            .from(this)
            .where(after?.let(ID::gt) ?: DSL.noCondition())
            .orderBy(ID)
            .limit(limit)
            .fetch {
                ReportEntry(
                    it[ID]!!,
                    it[ROOM_ID]!!,
                    Person(it[REPORTER_ID]!!, it[REPORTER_NICKNAME]!!),
                    Person(it[REPORTED_ID]!!, it[REPORTED_NICKNAME]!!),
                    ReportReason.valueOf(it[REASON]!!),
                    it[DETAIL]!!,
                    it[REPORTED_AT]!!.toInstant(),
                    it[MESSAGE_TEXT]?.let { text -> ReportedText(text, it[MESSAGE_SENT_AT]!!.toInstant(), it[hasPhoto]) },
                )
            }
    }

    override fun delete(id: UUID) = repository.deleteIfPresent(id)

    override fun deleteMailedBefore(time: Instant): Int = repository.deleteMailedBefore(time)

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
