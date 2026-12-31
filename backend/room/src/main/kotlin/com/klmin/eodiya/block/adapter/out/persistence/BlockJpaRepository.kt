package com.klmin.eodiya.block.adapter.out.persistence

import org.springframework.data.domain.Limit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

internal interface BlockJpaRepository : JpaRepository<BlockJpaEntity, BlockId> {
    @Modifying
    @Query("insert into BlockJpaEntity (id.blockerId, id.blockedId) values (:blockerId, :blockedId) on conflict do nothing")
    fun insertIfAbsent(blockerId: UUID, blockedId: UUID): Int

    @Modifying
    @Query("delete from BlockJpaEntity b where b.id.blockerId = :blockerId and b.id.blockedId = :blockedId")
    fun deleteExactly(blockerId: UUID, blockedId: UUID): Int

    @Modifying
    @Query("delete from BlockJpaEntity b where b.id.blockerId = :blockerId")
    fun deleteAllBy(blockerId: UUID)

    @Query("select b from BlockJpaEntity b where b.id.blockerId in :memberIds and b.id.blockedId in :memberIds")
    fun findAmong(memberIds: Collection<UUID>): List<BlockJpaEntity>

    @Query("select b.id.blockedId from BlockJpaEntity b where b.id.blockerId = :blockerId")
    fun findAllBlockedIds(blockerId: UUID): Set<UUID>

    @Query(
        """
        select b.id.blockedId from BlockJpaEntity b
        where b.id.blockerId = :blockerId and (:before is null or b.id.blockedId < :before)
        order by b.id.blockedId desc
        """,
    )
    fun findBlockedIds(blockerId: UUID, before: UUID?, limit: Limit): List<UUID>
}
