package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.room.domain.Participant
import java.util.UUID

interface GetPresenceUseCase {
    /** 지금 참여 중인 회원과 마지막 메시지 번호. 방이 없으면 아무도 없는 것으로 답한다. */
    fun getPresence(roomId: UUID): PresenceResult
}

data class PresenceResult(val participants: List<Participant>, val latestMessageSeq: Long)
