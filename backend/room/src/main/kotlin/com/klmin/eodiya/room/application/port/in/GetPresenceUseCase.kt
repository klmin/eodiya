package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.room.domain.Participant
import java.util.UUID

interface GetPresenceUseCase {
    /** 지금 참여 중인 회원, 방장, 방 이름, 마지막 메시지 번호, 지운 메시지의 수. 방이 없으면 아무도 없는 것으로 답한다. */
    fun getPresence(roomId: UUID): PresenceResult
}

/** blocks 는 참여자끼리의 차단. */
data class PresenceResult(val participants: List<Participant>, val blocks: List<Block>, val ownerId: UUID?, val roomName: String, val latestMessageSeq: Long, val deletedMessageCount: Long)
