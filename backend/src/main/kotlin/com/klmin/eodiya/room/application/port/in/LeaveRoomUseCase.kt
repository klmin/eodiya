package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

interface LeaveRoomUseCase {
    /** 방장이 나가면 다음 사람이 방장이 되고, 마지막 사람이 나가면 방이 없어진다. */
    fun leave(roomId: UUID, memberId: UUID)

    fun leaveAll(memberId: UUID)
}
