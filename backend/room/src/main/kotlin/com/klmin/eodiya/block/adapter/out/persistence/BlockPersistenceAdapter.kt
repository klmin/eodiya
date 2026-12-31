package com.klmin.eodiya.block.adapter.out.persistence

import com.klmin.eodiya.block.application.port.out.BlockPort
import com.klmin.eodiya.block.domain.Block
import org.springframework.data.domain.Limit
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class BlockPersistenceAdapter(private val repository: BlockJpaRepository) : BlockPort {

    override fun save(block: Block): Boolean = repository.insertIfAbsent(block.blockerId, block.blockedId) > 0

    override fun delete(block: Block): Boolean = repository.deleteExactly(block.blockerId, block.blockedId) > 0

    override fun deleteAllBy(blockerId: UUID) = repository.deleteAllBy(blockerId)

    override fun findAmong(memberIds: Collection<UUID>): List<Block> = repository.findAmong(memberIds).map { Block(it.id.blockerId, it.id.blockedId) }

    override fun findAllBlockedIds(blockerId: UUID): Set<UUID> = repository.findAllBlockedIds(blockerId)

    override fun findBlockedIds(blockerId: UUID, before: UUID?, limit: Int): List<UUID> = repository.findBlockedIds(blockerId, before, Limit.of(limit))
}
