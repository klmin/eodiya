package com.klmin.eodiya.block.application.port.`in`

import com.klmin.eodiya.block.domain.Block
import java.util.UUID

interface GetBlocksUseCase {
    /** 이 사람들끼리의 차단. */
    fun getAmong(memberIds: Collection<UUID>): List<Block>

    /** 이 사람이 차단한 모두. */
    fun getBlockedBy(blockerId: UUID): Set<UUID>

    fun getBlockedBy(blockerId: UUID, among: Collection<UUID>): Set<UUID> = getAmong(among + blockerId).filter { it.blockerId == blockerId }.map { it.blockedId }.toSet()

    fun getBlockersOf(blockedId: UUID, among: Collection<UUID>): Set<UUID> = getAmong(among + blockedId).filter { it.blockedId == blockedId }.map { it.blockerId }.toSet()
}
