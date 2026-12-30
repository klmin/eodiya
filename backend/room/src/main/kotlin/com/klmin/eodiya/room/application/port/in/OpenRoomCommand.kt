package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

data class OpenRoomCommand(val ownerId: UUID, val name: String)
