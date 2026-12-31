package com.klmin.eodiya.location.application.port.out

import com.klmin.eodiya.location.domain.Block
import com.klmin.eodiya.location.domain.MessageRead
import com.klmin.eodiya.location.domain.Participant
import com.klmin.eodiya.location.domain.RoomState
import java.util.UUID

/** 방의 주인인 서비스에 묻는다. 닿지 못하면 예외를 던진다. 모르는 채로 위치를 내보내지 않는다. */
interface RoomPort {
    fun getPresence(roomId: UUID): PresenceResult

    /** 이 회원의 이름으로 방에 말을 남긴다. */
    fun say(roomId: UUID, memberId: UUID, text: String)
}

/** 방이 없으면 participants 가 비어 있다. blocks 에 기본값을 두지 않는다. 빠진 답을 차단이 없는 것으로 읽으면 안 된다. reads 와 reactionChangeCount 는 room 이 아직 예전 버전이면 비어 있다. */
data class PresenceResult(val participants: List<Participant>, val blocks: List<Block>, val ownerId: UUID?, val roomName: String, val latestMessageSeq: Long, val deletedMessageCount: Long, val reads: List<MessageRead> = emptyList(), val reactionChangeCount: Long = 0) {
    val state get() = RoomState(roomName, latestMessageSeq, deletedMessageCount, ownerId, reads, reactionChangeCount)
}
