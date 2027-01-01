package com.klmin.eodiya.location.domain

import java.time.Instant
import java.util.UUID

/** 한 시점의 방: 지금 참여 중인 사람과 각자의 공유 상태. 누가 무엇을 볼 수 있는지는 여기서만 정한다. */
class LiveRoom(
    private val participants: List<LiveParticipant>,
    private val blocks: List<Block>,
    private val state: RoomState,
    private val now: Instant,
) {

    /** 참여자가 아니면 null. 공유를 켜지 않은 사람에게는 누가 켰는지만 보이고 위치는 보이지 않는다 (ADR 0001). */
    fun viewedBy(viewerId: UUID): LiveView? {
        val viewer = participants.find { it.memberId == viewerId } ?: return null
        return LiveView(
            sharing = viewer.isSharing(now),
            sharingExpiresAt = viewer.sharing?.takeIf { viewer.isSharing(now) }?.expiresAt,
            state = state.copy(reads = state.readsFor(viewerId)),
            participants = participants.map { VisibleParticipant(it.memberId, it.isSharing(now), it.locationFor(viewer), Block(viewerId, it.memberId) in blocks) },
        )
    }

    // 둘 중 하나의 공유가 끝나면 화면에서도 지워지게, 위치의 만료를 두 사람의 공유가 끝나는 시각까지로 줄인다
    private fun LiveParticipant.locationFor(viewer: LiveParticipant): LiveLocation? {
        if (location == null || !isSharing(now) || !viewer.isSharing(now)) return null
        // 어느 쪽이 차단했든 서로 보이지 않는다
        if (blocks.any { it.isBetween(memberId, viewer.memberId) }) return null
        val expiresAt = listOfNotNull(location.expiresAt, sharing?.expiresAt, viewer.sharing?.expiresAt).min()
        return location.copy(expiresAt = expiresAt).takeIf { now < expiresAt }
    }
}

data class Block(val blockerId: UUID, val blockedId: UUID) {
    fun isBetween(one: UUID, other: UUID) = (blockerId == one && blockedId == other) || (blockerId == other && blockedId == one)
}

/** 지금 방에 있는 사람. joinedAt 은 이번에 들어온 때다. */
data class Participant(val memberId: UUID, val joinedAt: Instant)

data class LiveParticipant(val participant: Participant, val sharing: Sharing?, val location: LiveLocation?) {
    val memberId: UUID get() = participant.memberId

    /** 나감 이벤트가 늦어 예전 공유가 남아 있어도, 이번 참여에서 켠 것이 아니면 꺼진 것이다. */
    fun isSharing(now: Instant): Boolean = sharing?.isActive(now) == true && sharing.joinedAt == participant.joinedAt
}

/** 위치와 상관없는 방의 값. 바뀌면 화면이 방이나 대화를 다시 읽는다. latestMessageSeq 는 새 메시지가, deletedMessageCount 는 지운 메시지가, reactionChangeCount 는 바뀐 반응이 있다는 신호다. */
data class RoomState(val name: String, val latestMessageSeq: Long, val deletedMessageCount: Long, val ownerId: UUID?, val reads: List<MessageRead> = emptyList(), val reactionChangeCount: Long = 0) {
    /** 남이 읽은 곳. 자기가 읽음 표시를 껐으면 남의 것도 보이지 않는다. */
    fun readsFor(viewerId: UUID): List<MessageRead> {
        val (mine, others) = reads.partition { it.memberId == viewerId }
        return if (mine.any { it.off }) emptyList() else others
    }
}

/** 들어온 뒤(after)부터 upTo 까지의 메시지를 읽었다. off 면 읽음 표시를 껐다. room 이 아직 예전 버전이면 오지 않는다. */
data class MessageRead(val memberId: UUID, val after: Long, val upTo: Long, val off: Boolean = false)

data class LiveView(
    val sharing: Boolean,
    val sharingExpiresAt: Instant?,
    val state: RoomState,
    val participants: List<VisibleParticipant>,
)

/** blocked 는 보는 사람이 차단했는지다. 상대가 나를 차단한 것은 알리지 않는다. */
data class VisibleParticipant(val memberId: UUID, val sharing: Boolean, val location: LiveLocation?, val blocked: Boolean = false)
