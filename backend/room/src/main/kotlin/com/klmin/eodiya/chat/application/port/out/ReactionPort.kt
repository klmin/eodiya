package com.klmin.eodiya.chat.application.port.out

import com.klmin.eodiya.chat.domain.Reaction
import java.util.UUID

interface ReactionPort {
    /** 메시지 번호마다 누가 무엇을 했는지. */
    fun findAll(roomId: UUID, seqs: Collection<Long>): Map<Long, Map<UUID, Reaction>>

    /** 다른 것을 했으면 바꾼다. 이미 같은 것을 했으면 false. 방 행을 잠근 뒤에 부른다. */
    fun save(roomId: UUID, seq: Long, memberId: UUID, reaction: Reaction): Boolean

    /** 한 것이 없으면 false. */
    fun delete(roomId: UUID, seq: Long, memberId: UUID): Boolean

    fun deleteAll(roomId: UUID, seq: Long)
}
