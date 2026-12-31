package com.klmin.eodiya.room.adapter.out.persistence

import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Embeddable
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.Table
import org.hibernate.annotations.BatchSize
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "rooms")
internal class RoomJpaEntity(
    id: UUID,
    name: String,
    ownerId: UUID,
    inviteCode: String,
    participants: Set<ParticipantEmbeddable>,
    lastMessageSeq: Long,
    deletedMessageCount: Long,
    reactionChangeCount: Long,
    lastActiveAt: Instant,
    createdAt: Instant,
) {

    @Id
    var id: UUID = id
        protected set

    @Column(nullable = false, length = 50)
    var name: String = name
        protected set

    @Column(name = "owner_id", nullable = false)
    var ownerId: UUID = ownerId
        protected set

    @Column(name = "invite_code", nullable = false, length = 32)
    var inviteCode: String = inviteCode
        protected set

    // 방 목록을 읽을 때 방마다 한 번씩 조회하지 않게 묶어서 읽는다
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "room_participants", joinColumns = [JoinColumn(name = "room_id")])
    @BatchSize(size = 50)
    var participants: MutableSet<ParticipantEmbeddable> = participants.toMutableSet()
        protected set

    @Column(name = "last_message_seq", nullable = false)
    var lastMessageSeq: Long = lastMessageSeq
        protected set

    @Column(name = "deleted_message_count", nullable = false)
    var deletedMessageCount: Long = deletedMessageCount
        protected set

    @Column(name = "reaction_change_count", nullable = false)
    var reactionChangeCount: Long = reactionChangeCount
        protected set

    @Column(name = "last_active_at", nullable = false)
    var lastActiveAt: Instant = lastActiveAt
        protected set

    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = createdAt
        protected set

    /** 컬렉션을 통째로 바꾸면 모두 지우고 다시 넣으므로, 달라진 참여자만 빼고 더한다. */
    fun update(name: String, ownerId: UUID, inviteCode: String, participants: Set<ParticipantEmbeddable>, lastMessageSeq: Long, deletedMessageCount: Long, reactionChangeCount: Long, lastActiveAt: Instant) {
        this.name = name
        this.lastMessageSeq = lastMessageSeq
        this.deletedMessageCount = deletedMessageCount
        this.reactionChangeCount = reactionChangeCount
        this.lastActiveAt = lastActiveAt
        this.ownerId = ownerId
        this.inviteCode = inviteCode
        this.participants.retainAll(participants)
        this.participants.addAll(participants)
    }
}

// 값 비교가 필요한 @Embeddable 은 data class 로 둔다 (엔티티가 아니다)
@Embeddable
internal data class ParticipantEmbeddable(
    @Column(name = "member_id", nullable = false)
    val memberId: UUID,
    @Column(name = "joined_at", nullable = false)
    val joinedAt: Instant,
    @Column(name = "joined_seq", nullable = false)
    val joinedSeq: Long,
)
