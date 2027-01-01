package com.klmin.eodiya.poll.adapter.`in`.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.poll.application.port.`in`.OpenPollCommand
import com.klmin.eodiya.poll.application.port.`in`.PollResult
import com.klmin.eodiya.poll.application.port.`in`.PollUseCase
import com.klmin.eodiya.poll.application.port.`in`.VoteCommand
import com.klmin.eodiya.poll.domain.Poll
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@RestController
@RequestMapping("/api/rooms/{roomId}/poll")
class PollController(private val pollUseCase: PollUseCase) {

    @GetMapping
    fun getPoll(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID): RoomPollResponse = RoomPollResponse(pollUseCase.get(roomId, memberId)?.let(PollResponse::from))

    // 방에 메시지와 알림이 가므로 자주 열고 마치지 못하게 한다
    @RateLimited("change-poll", limit = 20, periodSeconds = 600)
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun openPoll(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @Valid @RequestBody request: OpenPollRequest) {
        pollUseCase.open(OpenPollCommand(roomId, memberId, request.question!!, request.options!!.map { it.orEmpty() }, request.closesAt))
    }

    /** 보고 있던 투표를 그사이 마쳤으면 409 다. */
    @RateLimited("vote", limit = 60, periodSeconds = 60)
    @PutMapping("/{pollId}/vote")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun vote(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable pollId: UUID, @Valid @RequestBody request: VoteRequest) {
        pollUseCase.vote(VoteCommand(roomId, pollId, memberId, request.choices!!.filterNotNull().toSet()))
    }

    /** 마치고 결과를 방에 남긴다. 투표는 하루 동안 결과로 남는다. */
    @RateLimited("change-poll", limit = 20, periodSeconds = 600)
    @DeleteMapping("/{pollId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun closePoll(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable pollId: UUID) {
        pollUseCase.close(roomId, pollId, memberId)
    }
}

data class OpenPollRequest(
    @field:NotBlank @field:Size(max = Poll.QUESTION_MAX_LENGTH)
    val question: String?,
    @field:NotNull @field:Size(min = Poll.MIN_OPTIONS, max = Poll.MAX_OPTIONS)
    val options: List<String?>?,
    @field:Schema(types = ["string", "null"], format = "date-time", description = "이때 저절로 마친다. 없으면 누군가 마칠 때까지 이어진다")
    val closesAt: Instant? = null,
) {
    override fun toString() = "OpenPollRequest(****)"
}

data class VoteRequest(
    @field:NotNull @field:Size(max = Poll.MAX_OPTIONS)
    @field:Schema(description = "고른 options 의 자리(0부터). 비어 있으면 거둔다")
    val choices: List<Int?>?,
)

data class RoomPollResponse(
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "하고 있거나 마친 지 하루가 안 된 투표가 없으면 없다")
    val poll: PollResponse?,
)

data class PollResponse(
    @field:Schema(requiredMode = REQUIRED) val id: UUID,
    @field:Schema(requiredMode = REQUIRED) val question: String,
    @field:Schema(requiredMode = REQUIRED) val options: List<PollOptionResponse>,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "마감을 정하지 않았으면 없다") val closesAt: Instant?,
    @field:Schema(requiredMode = REQUIRED, description = "마쳐서 더 고를 수 없다") val closed: Boolean,
) {
    override fun toString() = "PollResponse(****)"

    companion object {
        fun from(result: PollResult) = with(result) {
            PollResponse(poll.id, poll.question, poll.options.mapIndexed { index, text -> PollOptionResponse(text, votes.filterValues { index in it }.keys) }, poll.closesAt, poll.isClosed)
        }
    }
}

data class PollOptionResponse(
    @field:Schema(requiredMode = REQUIRED) val text: String,
    @field:Schema(requiredMode = REQUIRED, description = "이것을 고른, 지금 방에 있는 사람") val memberIds: Set<UUID>,
)
