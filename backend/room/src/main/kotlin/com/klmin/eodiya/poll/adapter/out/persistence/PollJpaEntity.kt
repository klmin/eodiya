package com.klmin.eodiya.poll.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.io.Serializable
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "polls")
internal class PollJpaEntity(roomId: UUID, id: UUID, question: String, options: List<String>, openedBy: UUID?, closesAt: Instant?, closedAt: Instant?) {

    @Id
    @Column(name = "room_id")
    var roomId: UUID = roomId
        protected set

    @Column(nullable = false)
    var id: UUID = id
        protected set

    @Column(nullable = false, length = 100)
    var question: String = question
        protected set

    @Column(nullable = false, length = 50)
    var options: List<String> = options
        protected set

    @Column(name = "opened_by")
    var openedBy: UUID? = openedBy
        protected set

    @Column(name = "closes_at")
    var closesAt: Instant? = closesAt
        protected set

    @Column(name = "closed_at")
    var closedAt: Instant? = closedAt
        protected set
}

@Entity
@Table(name = "poll_votes")
internal class PollVoteJpaEntity(id: PollVoteId, choices: List<Int>) {

    @EmbeddedId
    var id: PollVoteId = id
        protected set

    @Column(nullable = false)
    var choices: List<Int> = choices
        protected set
}

@Embeddable
internal data class PollVoteId(
    @Column(name = "poll_id") val pollId: UUID,
    @Column(name = "member_id") val memberId: UUID,
) : Serializable
