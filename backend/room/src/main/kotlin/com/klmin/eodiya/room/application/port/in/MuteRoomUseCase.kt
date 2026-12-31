package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

interface MuteRoomUseCase {
    /** 이 방의 새 메시지 알림을 끄거나 켠다. 나에게만 해당하고 다른 참여자에게 알리지 않는다. */
    fun setMuted(roomId: UUID, memberId: UUID, muted: Boolean)
}
