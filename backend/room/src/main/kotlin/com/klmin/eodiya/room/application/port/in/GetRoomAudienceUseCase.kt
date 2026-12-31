package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

interface GetRoomAudienceUseCase {
    /** 이 방의 일로 알림을 받을 사람. 알림을 끈 사람은 빠진다. 방이 없으면 아무도 없다. */
    fun getAudience(roomId: UUID): RoomAudienceResult
}

data class RoomAudienceResult(val roomName: String, val memberIds: List<UUID>)
