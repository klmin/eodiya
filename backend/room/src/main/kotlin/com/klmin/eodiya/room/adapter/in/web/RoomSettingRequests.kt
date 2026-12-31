package com.klmin.eodiya.room.adapter.`in`.web

import com.klmin.eodiya.room.domain.Room
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

data class RenameRoomRequest(
    @field:NotBlank @field:Size(max = Room.NAME_MAX_LENGTH)
    val name: String?,
)

data class MuteRoomRequest(
    @field:NotNull
    val muted: Boolean?,
)
