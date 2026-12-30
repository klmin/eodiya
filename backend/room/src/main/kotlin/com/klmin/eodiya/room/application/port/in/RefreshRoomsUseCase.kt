package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

interface RefreshRoomsUseCase {
    /** 두 사람이 같이 있는 방마다, 누가 무엇을 볼 수 있는지가 바뀌었다고 알린다. */
    fun refreshShared(memberId: UUID, otherId: UUID)
}
