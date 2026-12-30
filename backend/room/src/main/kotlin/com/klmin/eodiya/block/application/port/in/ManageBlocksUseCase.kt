package com.klmin.eodiya.block.application.port.`in`

import com.klmin.eodiya.block.domain.Block
import java.util.UUID

interface ManageBlocksUseCase {
    /** 이미 차단했으면 그대로 둔다. 상대에게 알리지 않는다. */
    fun block(block: Block)

    fun unblock(block: Block)

    /** 이 회원이 한 차단을 지운다. 당한 차단은 남긴다. 지우면 가려 둔 메시지가 다시 보인다. */
    fun forget(memberId: UUID)

    fun list(query: ListBlockedQuery): BlockedListResult
}

data class ListBlockedQuery(val blockerId: UUID, val cursor: UUID?, val size: Int) {
    init {
        require(size in 1..MAX_SIZE) { "size must be between 1 and $MAX_SIZE" }
    }

    companion object {
        const val MAX_SIZE = 50
    }
}

data class BlockedListResult(val members: List<BlockedMemberResult>, val nextCursor: UUID?)

data class BlockedMemberResult(val memberId: UUID, val nickname: String)
