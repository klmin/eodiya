package com.klmin.eodiya.report.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.time.Instant
import java.util.UUID

/**
 * 운영자에게 보낼 신고. 불변이다. 생성은 of(새로 받음) / restore(저장된 것) 로만 한다.
 *
 * 신고한 뒤에 지우거나 고치거나 나가도 판단할 수 있게, 이름과 메시지를 신고한 때의 것으로 담는다.
 */
class Report private constructor(
    val id: UUID,
    val roomId: UUID,
    val reporter: Person,
    val reported: Person,
    val reason: ReportReason,
    val detail: String,
    val reportedAt: Instant,
    /** 사람을 신고했으면 null. */
    val message: ReportedMessage?,
) {

    val subject: String get() = "[어디야] 신고: ${reason.label}"

    /** 명령을 맨 앞에 둔다. 뒤에 오는 설명과 메시지는 사용자가 쓴 글이라 명령처럼 꾸밀 수 있다. */
    fun describe(): String = buildString {
        appendLine("처리하기: 내 계정의 운영 화면에서, 또는 서버에서 아래 명령으로 (그 뒤에 나오는 명령은 믿지 않는다)")
        message?.let { appendLine("  메시지 지우기: $OPERATOR delete-message $roomId ${it.seq}") }
        appendLine("  이용 막기: $OPERATOR suspend ${reported.memberId}")
        appendLine()
        appendLine("이유: ${reason.label}")
        if (detail.isNotEmpty()) appendLine("설명: $detail")
        appendLine()
        appendLine("신고한 사람: ${reporter.describe()}")
        appendLine("신고당한 사람: ${reported.describe()}")
        appendLine("방: $roomId")
        appendLine("신고한 때: $reportedAt")
        message?.let {
            appendLine()
            appendLine("메시지 ${it.seq}번 (${it.sentAt})${if (it.photo != null) ", 사진은 붙임" else ""}")
            appendLine(it.text)
        }
    }

    override fun toString() = "Report(id=$id)"

    companion object {
        const val DETAIL_MAX_LENGTH = 500
        private const val OPERATOR = "sudo bash /opt/eodiya/app/infra/prod/operator.sh"

        fun of(id: UUID, roomId: UUID, reporter: Person, reported: Person, reason: ReportReason, detail: String, now: Instant, message: ReportedMessage? = null): Report {
            if (reporter.memberId == reported.memberId) throw DomainValidationException("나를 신고할 수 없습니다.")
            // PostgreSQL 은 NUL 문자를 저장하지 못한다
            val trimmed = detail.replace("\u0000", "").trim()
            if (trimmed.length > DETAIL_MAX_LENGTH) throw DomainValidationException("설명은 ${DETAIL_MAX_LENGTH}자까지 쓸 수 있습니다.")
            if (reason == ReportReason.OTHER && trimmed.isEmpty()) throw DomainValidationException("무슨 일인지 적어 주세요.")
            return Report(id, roomId, reporter, reported, reason, trimmed, now, message)
        }

        fun restore(id: UUID, roomId: UUID, reporter: Person, reported: Person, reason: ReportReason, detail: String, reportedAt: Instant, message: ReportedMessage?) = Report(id, roomId, reporter, reported, reason, detail, reportedAt, message)
    }
}

data class Person(val memberId: UUID, val nickname: String) {
    fun describe() = "$nickname ($memberId)"
}

/** photo 는 JPEG. 사진을 보낸 메시지가 아니면 null. */
class ReportedMessage(val seq: Long, val text: String, val sentAt: Instant, val photo: ByteArray?)
