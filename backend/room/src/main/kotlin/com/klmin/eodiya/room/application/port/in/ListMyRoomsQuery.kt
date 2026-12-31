package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.room.domain.RoomCursor
import java.util.UUID

data class ListMyRoomsQuery(val memberId: UUID, val cursor: RoomCursor?, val size: Int) {
    init {
        require(size in 1..MAX_SIZE) { "size must be between 1 and $MAX_SIZE" }
    }

    companion object {
        const val MAX_SIZE = 50
    }
}
