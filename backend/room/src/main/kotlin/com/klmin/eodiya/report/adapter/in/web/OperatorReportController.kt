package com.klmin.eodiya.report.adapter.`in`.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.report.application.port.`in`.HandleReportsUseCase
import com.klmin.eodiya.report.application.port.`in`.ReportListResult
import com.klmin.eodiya.report.domain.ReportEntry
import com.klmin.eodiya.report.domain.ReportReason
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

/** 운영자만 부를 수 있다. 권한은 IdentitySecurityConfig 가 확인한다. 신고된 것만 볼 수 있고 대화를 열어 보는 길은 없다 (ADR 0047). */
@RestController
@RequestMapping("/api/operator/reports")
class OperatorReportController(private val handleReportsUseCase: HandleReportsUseCase) {

    /** 처리하지 않은 것을 오래된 것부터. */
    @GetMapping
    fun list(@RequestParam cursor: UUID?): ReportListResponse = ReportListResponse.from(handleReportsUseCase.list(cursor))

    @GetMapping("/{reportId}/photo", produces = [MediaType.IMAGE_JPEG_VALUE])
    fun viewPhoto(@PathVariable reportId: UUID): ResponseEntity<ByteArray> = ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(handleReportsUseCase.viewPhoto(reportId))

    /** 신고된 메시지를 모두에게서 지운다. 되돌릴 수 없다. 신고는 남는다. */
    @DeleteMapping("/{reportId}/message")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeMessage(@CurrentMemberId operatorId: UUID, @PathVariable reportId: UUID) {
        handleReportsUseCase.removeMessage(reportId)
        log.info("reported message removed: operatorId={}, reportId={}", operatorId, reportId)
    }

    /** 처리를 마쳤다. 신고한 내용도 지워진다. */
    @DeleteMapping("/{reportId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun close(@CurrentMemberId operatorId: UUID, @PathVariable reportId: UUID) {
        handleReportsUseCase.close(reportId)
        log.info("report closed: operatorId={}, reportId={}", operatorId, reportId)
    }

    private companion object {
        private val log = LoggerFactory.getLogger(OperatorReportController::class.java)
    }
}

data class ReportListResponse(
    @field:Schema(requiredMode = REQUIRED) val reports: List<ReportResponse>,
    @field:Schema(types = ["string", "null"], format = "uuid") val nextCursor: UUID?,
) {
    companion object {
        fun from(result: ReportListResult) = ReportListResponse(result.reports.map(ReportResponse::from), result.nextCursor)
    }
}

data class ReportResponse(
    @field:Schema(requiredMode = REQUIRED) val id: UUID,
    @field:Schema(requiredMode = REQUIRED) val reporterNickname: String,
    @field:Schema(requiredMode = REQUIRED) val reportedId: UUID,
    @field:Schema(requiredMode = REQUIRED) val reportedNickname: String,
    @field:Schema(requiredMode = REQUIRED) val reason: ReportReason,
    @field:Schema(requiredMode = REQUIRED) val detail: String,
    @field:Schema(requiredMode = REQUIRED) val reportedAt: Instant,
    @field:JsonInclude(NON_NULL) @field:Schema(description = "신고한 때의 메시지. 사람을 신고했으면 없다") val message: ReportedMessageResponse?,
) {
    override fun toString() = "ReportResponse(id=$id)"

    companion object {
        fun from(report: ReportEntry) = with(report) {
            ReportResponse(id, reporter.nickname, reported.memberId, reported.nickname, reason, detail, reportedAt, message?.let { ReportedMessageResponse(it.text, it.sentAt, it.hasPhoto) })
        }
    }
}

data class ReportedMessageResponse(
    @field:Schema(requiredMode = REQUIRED) val text: String,
    @field:Schema(requiredMode = REQUIRED) val sentAt: Instant,
    @field:Schema(requiredMode = REQUIRED) val photo: Boolean,
) {
    override fun toString() = "ReportedMessageResponse(****)"
}
