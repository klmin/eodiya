package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.common.security.Operators
import com.klmin.eodiya.member.application.port.`in`.CountMembersUseCase
import com.klmin.eodiya.member.application.port.`in`.SuspendMemberUseCase
import com.klmin.eodiya.member.application.port.`in`.SuspendedListResult
import com.klmin.eodiya.member.domain.MemberStats
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** 운영자만 부를 수 있다. 권한은 SecurityConfig 가 확인한다 (ADR 0047). */
@RestController
@RequestMapping("/api/operator")
class OperatorMemberController(
    private val suspendMemberUseCase: SuspendMemberUseCase,
    private val countMembersUseCase: CountMembersUseCase,
    private val loginSession: LoginSession,
    private val operators: Operators,
) {

    /** 수만 준다 (ADR 0048). */
    @GetMapping("/member-stats")
    fun count(): MemberStatsResponse = MemberStatsResponse.from(countMembersUseCase.count())

    /** 막힌 채 탈퇴한 계정은 나오지 않는다. 다시 가입하면 나온다. */
    @GetMapping("/suspended-members")
    fun listSuspended(@RequestParam cursor: UUID?): SuspendedListResponse = SuspendedListResponse.from(suspendMemberUseCase.listSuspended(cursor))

    /** 모든 기기가 로그아웃되어 푸시 알림과 열린 연결도 끊긴다. */
    @PutMapping("/suspended-members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun suspend(@CurrentMemberId operatorId: UUID, @PathVariable memberId: UUID) {
        if (operators.contains(memberId)) throw DomainValidationException("운영자는 막을 수 없습니다.")
        suspendMemberUseCase.suspend(memberId)
        loginSession.closeAll(memberId)
        log.info("suspended by operator: operatorId={}, memberId={}", operatorId, memberId)
    }

    @DeleteMapping("/suspended-members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun lift(@CurrentMemberId operatorId: UUID, @PathVariable memberId: UUID) {
        suspendMemberUseCase.lift(memberId)
        log.info("suspension lifted by operator: operatorId={}, memberId={}", operatorId, memberId)
    }

    private companion object {
        private val log = LoggerFactory.getLogger(OperatorMemberController::class.java)
    }
}

data class SuspendedListResponse(
    @field:Schema(requiredMode = REQUIRED) val members: List<SuspendedMemberResponse>,
    @field:Schema(types = ["string", "null"], format = "uuid") val nextCursor: UUID?,
) {
    companion object {
        fun from(result: SuspendedListResult) = SuspendedListResponse(result.members.map { SuspendedMemberResponse(it.memberId, it.nickname, it.suspendedAt) }, result.nextCursor)
    }
}

data class SuspendedMemberResponse(
    @field:Schema(requiredMode = REQUIRED) val memberId: UUID,
    @field:Schema(requiredMode = REQUIRED) val nickname: String,
    @field:Schema(requiredMode = REQUIRED) val suspendedAt: Instant,
)

data class MemberStatsResponse(
    @field:Schema(requiredMode = REQUIRED) val members: Int,
    @field:Schema(requiredMode = REQUIRED) val suspended: Int,
    @field:Schema(requiredMode = REQUIRED, description = "최근 날부터") val joined: List<DailyJoinedResponse>,
) {
    companion object {
        fun from(stats: MemberStats) = MemberStatsResponse(stats.members, stats.suspended, stats.joined.map { DailyJoinedResponse(it.date, it.count) })
    }
}

data class DailyJoinedResponse(
    @field:Schema(requiredMode = REQUIRED) val date: LocalDate,
    @field:Schema(requiredMode = REQUIRED) val count: Int,
)
