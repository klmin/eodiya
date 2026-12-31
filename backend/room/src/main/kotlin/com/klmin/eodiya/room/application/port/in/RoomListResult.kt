package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.room.domain.Room
import java.util.UUID

data class RoomListResult(val rooms: List<RoomSummaryResult>, val nextCursor: UUID?)

data class RoomSummaryResult(val room: Room, val unreadCount: Long, val muted: Boolean)
