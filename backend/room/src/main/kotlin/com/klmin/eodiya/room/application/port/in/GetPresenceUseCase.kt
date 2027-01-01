package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.room.domain.Participant
import java.util.UUID

interface GetPresenceUseCase {
    /** 지금 참여 중인 회원, 방장, 방 이름, 마지막 메시지 번호, 지운 메시지의 수, 반응이 바뀐 횟수, 각자 읽은 곳. 방이 없으면 아무도 없는 것으로 답한다. */
    fun getPresence(roomId: UUID): PresenceResult
}

/** blocks 는 참여자끼리의 차단. */
data class PresenceResult(val participants: List<Participant>, val blocks: List<Block>, val ownerId: UUID?, val roomName: String, val latestMessageSeq: Long, val deletedMessageCount: Long, val reactionChangeCount: Long, val reads: List<ReadResult>)

/** after 뒤부터 upTo 까지 읽었다. after 는 들어온 때의 번호라, 그 앞의 메시지는 읽은 것으로 세지 않는다. off 는 읽음 표시를 껐다는 뜻으로, 아무것도 읽지 않은 것으로 답하고 남이 읽은 것도 보여 주지 않는다. */
data class ReadResult(val memberId: UUID, val after: Long, val upTo: Long, val off: Boolean = false)
