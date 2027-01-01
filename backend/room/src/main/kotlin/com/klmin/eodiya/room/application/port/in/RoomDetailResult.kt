package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.room.domain.Reminder
import com.klmin.eodiya.room.domain.Room
import java.util.UUID

/** 참여자에게 보이는 방. nicknames 는 참여자 id -> 닉네임, blockedIds 는 보는 사람이 차단한 참여자, muted 는 보는 사람이 알림을 껐는지, reminder 는 약속을 얼마 전에 알릴지. */
data class RoomDetailResult(val room: Room, val nicknames: Map<UUID, String>, val blockedIds: Set<UUID>, val muted: Boolean, val reminder: Reminder)
