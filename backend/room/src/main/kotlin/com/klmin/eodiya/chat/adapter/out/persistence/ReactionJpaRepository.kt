package com.klmin.eodiya.chat.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

internal interface ReactionJpaRepository : JpaRepository<ReactionJpaEntity, ReactionId> {
    @Query("select r from ReactionJpaEntity r where r.id.roomId = :roomId and r.id.seq in :seqs")
    fun findAll(roomId: UUID, seqs: Collection<Long>): List<ReactionJpaEntity>

    @Modifying
    @Query("delete from ReactionJpaEntity r where r.id.roomId = :roomId and r.id.seq = :seq")
    fun deleteAll(roomId: UUID, seq: Long)
}
