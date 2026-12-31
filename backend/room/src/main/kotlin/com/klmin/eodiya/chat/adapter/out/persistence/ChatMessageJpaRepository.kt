package com.klmin.eodiya.chat.adapter.out.persistence

import org.springframework.data.domain.Limit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

internal interface ChatMessageJpaRepository : JpaRepository<ChatMessageJpaEntity, UUID> {
    fun findByRoomIdAndSeq(roomId: UUID, seq: Long): ChatMessageJpaEntity?

    fun findByRoomIdAndSenderIdAndRequestId(roomId: UUID, senderId: UUID, requestId: UUID): ChatMessageJpaEntity?

    fun findByRoomIdAndSeqIn(roomId: UUID, seqs: Collection<Long>): List<ChatMessageJpaEntity>

    @Query("select m from ChatMessageJpaEntity m where m.roomId = :roomId and m.seq < :before and m.seq > :after order by m.seq desc")
    fun findBefore(roomId: UUID, before: Long, after: Long, limit: Limit): List<ChatMessageJpaEntity>

    @Query("select m from ChatMessageJpaEntity m where m.roomId = :roomId and m.seq > :after order by m.seq")
    fun findAfter(roomId: UUID, after: Long, limit: Limit): List<ChatMessageJpaEntity>
}
