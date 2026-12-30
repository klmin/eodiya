package com.klmin.eodiya.location.application.port.out

import com.klmin.eodiya.location.domain.Participant
import java.util.UUID

/** 방의 주인인 서비스에 묻는다. 닿지 못하면 예외를 던진다. 모르는 채로 위치를 내보내지 않는다. */
interface RoomPort {
    fun getPresence(roomId: UUID): PresenceResult

    /** 이 회원의 이름으로 방에 말을 남긴다. */
    fun say(roomId: UUID, memberId: UUID, text: String)
}

/** 방이 없으면 participants 가 비어 있다. */
data class PresenceResult(val participants: List<Participant>, val latestMessageSeq: Long)
