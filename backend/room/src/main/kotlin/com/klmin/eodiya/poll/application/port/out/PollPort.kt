package com.klmin.eodiya.poll.application.port.out

import com.klmin.eodiya.poll.domain.Poll
import java.time.Instant
import java.util.UUID

interface PollPort {
    fun find(roomId: UUID): Poll?

    /** 아직 마치지 않았고 마감이 가장 오래 지난 투표의 방. 잠그지 않는다. */
    fun findRoomDue(now: Instant): UUID?

    fun save(poll: Poll)

    /** 고른 것도 함께 지운다. */
    fun delete(roomId: UUID)

    /** 이때까지 마친 것을 고른 것과 함께 지운다. */
    fun deleteClosedBefore(time: Instant)

    /** 고른 사람마다 고른 것의 자리. */
    fun findVotes(pollId: UUID): Map<UUID, Set<Int>>

    /** 앞서 고른 것을 모두 바꾼다. 비어 있으면 지운다. */
    fun saveVote(pollId: UUID, memberId: UUID, choices: Set<Int>)
}
