package com.klmin.eodiya.block.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.util.UUID

/** blocker 가 blocked 를 차단했다. 위치는 서로 보이지 않고, 메시지는 차단한 쪽에만 보이지 않는다. */
data class Block(val blockerId: UUID, val blockedId: UUID) {
    init {
        if (blockerId == blockedId) throw DomainValidationException("자신은 차단할 수 없습니다.")
    }
}
