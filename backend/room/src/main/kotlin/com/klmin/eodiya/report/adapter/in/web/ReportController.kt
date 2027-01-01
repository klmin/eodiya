package com.klmin.eodiya.report.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.report.application.port.`in`.ReportCommand
import com.klmin.eodiya.report.application.port.`in`.ReportTarget
import com.klmin.eodiya.report.application.port.`in`.ReportUseCase
import com.klmin.eodiya.report.domain.Report
import com.klmin.eodiya.report.domain.ReportReason
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 운영자의 메일함을 채우지 못하게 두 가지를 합쳐 센다. 받을 곳을 정하지 않은 서버면 503 이다. */
@RestController
@RequestMapping("/api/rooms/{roomId}")
class ReportController(private val reportUseCase: ReportUseCase) {

    /** 내용을 볼 수 있는 메시지만. 신고한 때의 내용과 사진이 함께 간다. */
    @RateLimited("report", limit = 10, periodSeconds = 3600)
    @PostMapping("/messages/{seq}/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun reportMessage(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable seq: Long, @Valid @RequestBody request: ReportRequest) {
        reportUseCase.report(request.toCommand(roomId, memberId, ReportTarget.Message(seq)))
    }

    @RateLimited("report", limit = 10, periodSeconds = 3600)
    @PostMapping("/participants/{participantId}/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun reportParticipant(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable participantId: UUID, @Valid @RequestBody request: ReportRequest) {
        reportUseCase.report(request.toCommand(roomId, memberId, ReportTarget.Participant(participantId)))
    }
}

data class ReportRequest(
    @field:NotNull
    val reason: ReportReason?,
    @field:Size(max = Report.DETAIL_MAX_LENGTH)
    @field:Schema(types = ["string", "null"], description = "OTHER 면 꼭 있어야 한다")
    val detail: String? = null,
) {
    fun toCommand(roomId: UUID, reporterId: UUID, target: ReportTarget) = ReportCommand(roomId, reporterId, target, reason!!, detail.orEmpty())

    override fun toString() = "ReportRequest(reason=$reason)"
}
