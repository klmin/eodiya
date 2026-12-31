package com.klmin.eodiya.block.application.service

import com.klmin.eodiya.block.application.port.`in`.BlockedListResult
import com.klmin.eodiya.block.application.port.`in`.BlockedMemberResult
import com.klmin.eodiya.block.application.port.`in`.GetBlocksUseCase
import com.klmin.eodiya.block.application.port.`in`.ListBlockedQuery
import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.application.port.out.BlockPort
import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.block.domain.BlockChanged
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class BlockService(
    private val blockPort: BlockPort,
    private val getMembersUseCase: GetMembersUseCase,
    private val events: ApplicationEventPublisher,
) : ManageBlocksUseCase,
    GetBlocksUseCase {

    // 둘 다 붙잡아 두어, 겹친 탈퇴가 지나간 뒤에 차단이 남지 않게 한다
    @Transactional
    override fun block(block: Block) {
        getMembersUseCase.holdActive(block.blockerId)
        getMembersUseCase.holdActive(block.blockedId)
        if (blockPort.save(block)) events.publishEvent(BlockChanged(block))
    }

    @Transactional
    override fun unblock(block: Block) {
        if (blockPort.delete(block)) events.publishEvent(BlockChanged(block))
    }

    @Transactional
    override fun forget(memberId: UUID) = blockPort.deleteAllBy(memberId)

    override fun list(query: ListBlockedQuery): BlockedListResult {
        // 한 개 더 읽어서 다음 페이지가 있는지 본다
        val ids = blockPort.findBlockedIds(query.blockerId, query.cursor, query.size + 1)
        val page = ids.take(query.size)
        val nicknames = getMembersUseCase.getNicknames(page)
        return BlockedListResult(page.map { BlockedMemberResult(it, nicknames.getValue(it)) }, page.lastOrNull()?.takeIf { ids.size > query.size })
    }

    override fun getBlockedBy(blockerId: UUID): Set<UUID> = blockPort.findAllBlockedIds(blockerId)

    override fun getAmong(memberIds: Collection<UUID>): List<Block> = blockPort.findAmong(memberIds)
}
