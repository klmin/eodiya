package com.klmin.eodiya.room.adapter.`in`.web

import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.domain.Room
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.util.UUID

data class OpenRoomRequest(
    @field:NotBlank @field:Size(max = Room.NAME_MAX_LENGTH)
    val name: String?,
) {
    fun toCommand(ownerId: UUID) = OpenRoomCommand(ownerId, name!!)
}
