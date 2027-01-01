package com.klmin.eodiya.poll.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface PollJpaRepository : JpaRepository<PollJpaEntity, UUID> {
    @Modifying
    @Query("delete from PollJpaEntity p where p.roomId = :roomId")
    fun deleteByRoom(roomId: UUID)

    @Query("select p.roomId from PollJpaEntity p where p.closesAt <= :now order by p.closesAt limit 1")
    fun findRoomDue(now: Instant): UUID?
}

internal interface PollVoteJpaRepository : JpaRepository<PollVoteJpaEntity, PollVoteId> {
    @Query("select v from PollVoteJpaEntity v where v.id.pollId = :pollId")
    fun findAllByPoll(pollId: UUID): List<PollVoteJpaEntity>
}
