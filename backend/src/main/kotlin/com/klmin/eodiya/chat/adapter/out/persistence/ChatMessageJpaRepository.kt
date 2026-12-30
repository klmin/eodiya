package com.klmin.eodiya.chat.adapter.out.persistence

import org.springframework.data.domain.Limit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface ChatMessageJpaRepository : JpaRepository<ChatMessageJpaEntity, UUID> {
    @Query("select max(m.seq) from ChatMessageJpaEntity m where m.roomId = :roomId")
    fun findLatestSeq(roomId: UUID): Long?

    @Query("select m from ChatMessageJpaEntity m where m.roomId = :roomId and m.seq < :seq and m.sentAt >= :since order by m.seq desc")
    fun findBefore(roomId: UUID, seq: Long, since: Instant, limit: Limit): List<ChatMessageJpaEntity>

    @Query("select m from ChatMessageJpaEntity m where m.roomId = :roomId and m.seq > :seq and m.sentAt >= :since order by m.seq")
    fun findAfter(roomId: UUID, seq: Long, since: Instant, limit: Limit): List<ChatMessageJpaEntity>
}
