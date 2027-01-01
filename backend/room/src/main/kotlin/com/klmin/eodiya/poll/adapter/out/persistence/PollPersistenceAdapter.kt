package com.klmin.eodiya.poll.adapter.out.persistence

import com.klmin.eodiya.poll.application.port.out.PollPort
import com.klmin.eodiya.poll.domain.Poll
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

@Component
internal class PollPersistenceAdapter(private val polls: PollJpaRepository, private val votes: PollVoteJpaRepository) : PollPort {

    override fun find(roomId: UUID): Poll? = polls.findByIdOrNull(roomId)?.run { Poll.restore(id, roomId, question, options, openedBy, closesAt, closedAt) }

    override fun findRoomDue(now: Instant): UUID? = polls.findRoomDue(now)

    override fun save(poll: Poll) {
        polls.save(with(poll) { PollJpaEntity(roomId, id, question, options, openedBy, closesAt, closedAt) })
    }

    override fun delete(roomId: UUID) = polls.deleteByRoom(roomId)

    override fun deleteClosedBefore(time: Instant) = polls.deleteClosedBefore(time)

    override fun findVotes(pollId: UUID): Map<UUID, Set<Int>> = votes.findAllByPoll(pollId).associate { it.id.memberId to it.choices.toSet() }

    override fun saveVote(pollId: UUID, memberId: UUID, choices: Set<Int>) {
        val id = PollVoteId(pollId, memberId)
        if (choices.isEmpty()) votes.deleteById(id) else votes.save(PollVoteJpaEntity(id, choices.sorted()))
    }
}
