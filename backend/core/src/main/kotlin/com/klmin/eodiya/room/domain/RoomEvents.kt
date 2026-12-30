package com.klmin.eodiya.room.domain

import java.util.UUID

/** 처음 들어온 경우에만 나온다. 이미 참여 중인 사람이 링크를 다시 누르면 나오지 않는다. */
data class RoomJoined(val roomId: UUID, val memberId: UUID)

/** memberIds 는 이 방에서 빠진 사람. 방이 없어지면 모두가 들어간다. */
data class RoomLeft(val roomId: UUID, val memberIds: List<UUID>)
