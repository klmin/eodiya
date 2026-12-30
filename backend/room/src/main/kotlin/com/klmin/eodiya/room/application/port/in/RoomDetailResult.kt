package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.room.domain.Room
import java.util.UUID

/** 참여자에게 보이는 방. nicknames 는 참여자 id -> 닉네임, blockedIds 는 보는 사람이 차단한 참여자. */
data class RoomDetailResult(val room: Room, val nicknames: Map<UUID, String>, val blockedIds: Set<UUID>)
