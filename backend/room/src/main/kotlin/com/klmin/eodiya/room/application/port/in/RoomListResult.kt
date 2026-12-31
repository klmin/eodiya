package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.room.domain.Room
import com.klmin.eodiya.room.domain.RoomCursor

data class RoomListResult(val rooms: List<RoomSummaryResult>, val nextCursor: RoomCursor?)

data class RoomSummaryResult(val room: Room, val unreadCount: Long, val muted: Boolean)
