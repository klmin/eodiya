package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

/** 방장만 할 수 있는 일. */
interface ManageRoomUseCase {
    fun delete(roomId: UUID, requesterId: UUID)

    fun renewInviteCode(roomId: UUID, requesterId: UUID): RoomDetailResult
}
