package com.klmin.eodiya.room.domain

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.error.ForbiddenException
import java.time.Instant
import java.util.UUID

/**
 * 계속 열려 있는 채팅방 같은 방. 불변이고, 바꾸면 새 Room 을 돌려준다.
 *
 * 방에 들어오는 것과 위치를 공유하는 것은 별개다. 참여만으로는 위치가 보이지 않는다 (ADR 0001).
 * participants 는 들어온 순서이고 방장이 항상 들어 있다.
 */
class Room private constructor(
    val id: UUID,
    val name: String,
    val ownerId: UUID,
    val inviteCode: InviteCode,
    val participants: List<Participant>,
    val lastMessageSeq: Long,
    val deletedMessageCount: Long,
    val reactionChangeCount: Long,
    val lastActiveAt: Instant,
    val createdAt: Instant,
) {
    fun hasParticipant(memberId: UUID): Boolean = participants.any { it.memberId == memberId }

    /** 초대 링크로 들어온다. 이미 참여 중이면 그대로다(링크를 여러 번 눌러도 된다). */
    fun join(memberId: UUID, now: Instant): Room {
        if (hasParticipant(memberId)) return this
        if (participants.size >= MAX_PARTICIPANTS) {
            throw ConflictException("방이 가득 찼습니다. (최대 ${MAX_PARTICIPANTS}명)")
        }
        return with(participants = participants + Participant(memberId, now, lastMessageSeq))
    }

    /** 다음 메시지의 번호를 매긴다. 번호는 바뀐 방의 lastMessageSeq 다. */
    fun nextMessage(now: Instant): Room = with(lastMessageSeq = lastMessageSeq + 1, lastActiveAt = now)

    /** 메시지 하나를 지웠다. 번호는 그대로라, 열려 있는 화면은 이 수로 알아챈다. */
    fun messageDeleted(): Room = with(deletedMessageCount = deletedMessageCount + 1)

    /** 메시지 하나의 반응이 바뀌었다. 열려 있는 화면은 이 수로 알아챈다. */
    fun reactionChanged(): Room = with(reactionChangeCount = reactionChangeCount + 1)

    /** 볼 수 있는 메시지 가운데 readSeq 뒤의 것. 방을 읽은 뒤에 readSeq 를 읽어 더 클 수도 있다. */
    fun unreadCount(memberId: UUID, readSeq: Long): Long = (lastMessageSeq - maxOf(readSeq, joinedSeq(memberId))).coerceAtLeast(0)

    /** 이 참여자가 볼 수 있는 마지막 메시지의 번호. 들어온 뒤에 온 것이 없으면 null. */
    fun lastVisibleSeq(memberId: UUID): Long? = lastMessageSeq.takeIf { it > joinedSeq(memberId) }

    private fun joinedSeq(memberId: UUID): Long = participants.first { it.memberId == memberId }.joinedSeq

    /** 방장이 나가면 가장 먼저 들어온 사람이 방장이 된다. 아무도 남지 않으면 null 이고, 방은 없어진다. */
    fun leave(memberId: UUID): Room? {
        val remaining = participants.filterNot { it.memberId == memberId }
        val nextOwner = remaining.find { it.memberId == ownerId } ?: remaining.firstOrNull() ?: return null
        return with(ownerId = nextOwner.memberId, participants = remaining)
    }

    /** 방장이 내보낸다. 예전 링크로 바로 돌아오지 못하게 초대 링크도 새로 만든다. */
    fun remove(memberId: UUID, requesterId: UUID): Room {
        requireOwner(requesterId)
        if (memberId == ownerId) throw DomainValidationException("방장은 자신을 내보낼 수 없습니다.")
        return with(
            inviteCode = InviteCode.generate(),
            participants = participants.filterNot { it.memberId == memberId },
        )
    }

    fun rename(name: String, requesterId: UUID): Room {
        requireOwner(requesterId)
        return with(name = validName(name))
    }

    /** 방에 있는 다른 사람에게 방장을 넘긴다. */
    fun handOver(memberId: UUID, requesterId: UUID): Room {
        requireOwner(requesterId)
        if (!hasParticipant(memberId)) throw DomainValidationException("방에 있는 사람에게만 넘길 수 있습니다.")
        return with(ownerId = memberId)
    }

    /** 초대 링크를 새로 만든다. 예전 링크로는 더 들어올 수 없다. */
    fun renewInviteCode(requesterId: UUID): Room {
        requireOwner(requesterId)
        return with(inviteCode = InviteCode.generate())
    }

    fun requireOwner(memberId: UUID) {
        if (ownerId != memberId) throw ForbiddenException("방장만 할 수 있습니다.")
    }

    private fun with(
        name: String = this.name,
        ownerId: UUID = this.ownerId,
        inviteCode: InviteCode = this.inviteCode,
        participants: List<Participant> = this.participants,
        lastMessageSeq: Long = this.lastMessageSeq,
        deletedMessageCount: Long = this.deletedMessageCount,
        reactionChangeCount: Long = this.reactionChangeCount,
        lastActiveAt: Instant = this.lastActiveAt,
    ) = Room(id, name, ownerId, inviteCode, participants, lastMessageSeq, deletedMessageCount, reactionChangeCount, lastActiveAt, createdAt)

    companion object {
        const val NAME_MAX_LENGTH = 50
        const val MAX_PARTICIPANTS = 20

        fun open(id: UUID, name: String, ownerId: UUID, now: Instant): Room = Room(id, validName(name), ownerId, InviteCode.generate(), listOf(Participant(ownerId, now, 0)), 0, 0, 0, now, now)

        private fun validName(name: String): String {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed.length > NAME_MAX_LENGTH) {
                throw DomainValidationException("방 이름은 1~${NAME_MAX_LENGTH}자여야 합니다.")
            }
            return trimmed
        }

        fun restore(
            id: UUID,
            name: String,
            ownerId: UUID,
            inviteCode: InviteCode,
            participants: List<Participant>,
            lastMessageSeq: Long,
            deletedMessageCount: Long,
            reactionChangeCount: Long,
            lastActiveAt: Instant,
            createdAt: Instant,
        ) = Room(id, name, ownerId, inviteCode, participants, lastMessageSeq, deletedMessageCount, reactionChangeCount, lastActiveAt, createdAt)
    }
}
