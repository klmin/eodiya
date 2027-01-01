package com.klmin.eodiya.report.domain

import java.time.Instant
import java.util.UUID

/** 운영자가 목록에서 보는 신고. 사진은 커서 따로 읽는다. */
data class ReportEntry(
    val id: UUID,
    val roomId: UUID,
    val reporter: Person,
    val reported: Person,
    val reason: ReportReason,
    val detail: String,
    val reportedAt: Instant,
    /** 사람을 신고했으면 null. */
    val message: ReportedText?,
) {
    override fun toString() = "ReportEntry(id=$id)"
}

data class ReportedText(val text: String, val sentAt: Instant, val hasPhoto: Boolean) {
    override fun toString() = "ReportedText(****)"
}
