package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.room.domain.Participant
import java.util.UUID

/** 다른 기능이 방 참여자만 할 수 있는 일을 할 때 쓴다. 참여자가 아니면 RoomNotFoundException. */
interface CheckParticipationUseCase {
    fun requireParticipant(roomId: UUID, memberId: UUID): Participant

    /** 부르는 쪽 트랜잭션이 끝날 때까지 방을 잠근다. 나가기·방 없애기와 겹치지 않고, 같은 방의 일이 한 줄로 선다. */
    fun lockAsParticipant(roomId: UUID, memberId: UUID): Participant
}
