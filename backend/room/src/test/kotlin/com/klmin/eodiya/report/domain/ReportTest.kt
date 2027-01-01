package com.klmin.eodiya.report.domain

import com.klmin.eodiya.common.error.DomainValidationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ReportTest {

    private val me = Person(UUID.randomUUID(), "민")
    private val other = Person(UUID.randomUUID(), "친구")

    @Test
    fun rejectsMyselfAndMissingOrTooLongDetail() {
        listOf({ report(reported = me) }, { report(reason = ReportReason.OTHER, detail = " \u0000 ") }, { report(detail = "가".repeat(501)) }).forEach {
            assertThatThrownBy { it() }.isInstanceOf(DomainValidationException::class.java)
        }
        assertThat(report(reason = ReportReason.OTHER, detail = " 이상해요 ").detail).isEqualTo("이상해요")
    }

    @Test
    fun describesWhatTheOperatorNeedsToDecide() {
        val message = ReportedMessage(7, "나쁜 말", Instant.EPOCH, ByteArray(1))
        val mail = report(detail = "자꾸 그래요", message = message)

        assertThat(mail.subject).isEqualTo("[어디야] 신고: 욕설·괴롭힘")
        assertThat(mail.describe()).contains("자꾸 그래요", "신고한 사람: 민 (${me.memberId})", "신고당한 사람: 친구 (${other.memberId})", mail.roomId.toString(), "메시지 7번", "사진은 붙임", "나쁜 말")
        assertThat(mail.describe().lines().take(3)).anyMatch { it.endsWith("operator.sh delete-message ${mail.roomId} 7") }.anyMatch { it.endsWith("operator.sh suspend ${other.memberId}") }
        assertThat(report().describe()).doesNotContain("설명", "메시지")
        assertThat("$mail").doesNotContain("나쁜 말", "자꾸", "민")
    }

    private fun report(reported: Person = other, reason: ReportReason = ReportReason.ABUSE, detail: String = "", message: ReportedMessage? = null) = Report.of(UUID.randomUUID(), UUID.randomUUID(), me, reported, reason, detail, Instant.EPOCH, message)
}
