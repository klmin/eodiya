package com.klmin.eodiya.block.application.port.out

import com.klmin.eodiya.block.domain.Block
import java.util.UUID

interface BlockPort {
    /** 이미 있으면 false */
    fun save(block: Block): Boolean

    /** 없으면 false */
    fun delete(block: Block): Boolean

    fun deleteAllBy(blockerId: UUID)

    fun findAmong(memberIds: Collection<UUID>): List<Block>

    fun findAllBlockedIds(blockerId: UUID): Set<UUID>

    /** 차단당한 회원 id 의 역순. before 보다 앞의 것만. */
    fun findBlockedIds(blockerId: UUID, before: UUID?, limit: Int): List<UUID>
}
