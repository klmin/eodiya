package com.klmin.eodiya.poll.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface PollJpaRepository : JpaRepository<PollJpaEntity, UUID> {
    // 같은 방에 바로 새로 열 수 있게, 읽어 둔 것도 잊는다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from PollJpaEntity p where p.roomId = :roomId")
    fun deleteByRoom(roomId: UUID)

    @Modifying
    @Query("delete from PollJpaEntity p where p.closedAt <= :time")
    fun deleteClosedBefore(time: Instant)

    @Query("select p.roomId from PollJpaEntity p where p.closedAt is null and p.closesAt <= :now order by p.closesAt limit 1")
    fun findRoomDue(now: Instant): UUID?
}

internal interface PollVoteJpaRepository : JpaRepository<PollVoteJpaEntity, PollVoteId> {
    @Query("select v from PollVoteJpaEntity v where v.id.pollId = :pollId")
    fun findAllByPoll(pollId: UUID): List<PollVoteJpaEntity>
}
