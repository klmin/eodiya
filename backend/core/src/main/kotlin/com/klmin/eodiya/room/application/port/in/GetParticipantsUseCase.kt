package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

interface GetParticipantsUseCase {
    /** 지금 참여 중인 회원. 방이 없으면 비어 있다. */
    fun getParticipantIds(roomId: UUID): List<UUID>
}
