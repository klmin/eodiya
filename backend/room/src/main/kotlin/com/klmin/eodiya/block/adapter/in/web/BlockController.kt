package com.klmin.eodiya.block.adapter.`in`.web

import com.klmin.eodiya.block.application.port.`in`.BlockedListResult
import com.klmin.eodiya.block.application.port.`in`.ListBlockedQuery
import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 내가 차단한 사람. 다른 사람의 차단은 볼 수도 바꿀 수도 없다. */
@RestController
@RequestMapping("/api/me/blocks")
class BlockController(private val manageBlocksUseCase: ManageBlocksUseCase) {

    @GetMapping
    fun listBlocked(
        @CurrentMemberId memberId: UUID,
        @RequestParam cursor: UUID?,
        @RequestParam(defaultValue = "20") @Min(1) @Max(ListBlockedQuery.MAX_SIZE.toLong()) size: Int,
    ): BlockedListResponse = BlockedListResponse.from(manageBlocksUseCase.list(ListBlockedQuery(memberId, cursor, size)))

    @RateLimited("block-member", limit = 60, periodSeconds = 60)
    @PutMapping("/{blockedId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun block(@CurrentMemberId memberId: UUID, @PathVariable blockedId: UUID) = manageBlocksUseCase.block(Block(memberId, blockedId))

    @DeleteMapping("/{blockedId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unblock(@CurrentMemberId memberId: UUID, @PathVariable blockedId: UUID) = manageBlocksUseCase.unblock(Block(memberId, blockedId))
}

data class BlockedListResponse(
    @field:Schema(requiredMode = REQUIRED) val members: List<BlockedMemberResponse>,
    @field:Schema(types = ["string", "null"], format = "uuid") val nextCursor: UUID?,
) {
    companion object {
        fun from(result: BlockedListResult) = BlockedListResponse(result.members.map { BlockedMemberResponse(it.memberId, it.nickname) }, result.nextCursor)
    }
}

data class BlockedMemberResponse(
    @field:Schema(requiredMode = REQUIRED) val memberId: UUID,
    @field:Schema(requiredMode = REQUIRED) val nickname: String,
)
