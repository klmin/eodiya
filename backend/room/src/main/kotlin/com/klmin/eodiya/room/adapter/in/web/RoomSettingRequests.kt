package com.klmin.eodiya.room.adapter.`in`.web

import com.klmin.eodiya.room.domain.Reminder
import com.klmin.eodiya.room.domain.Room
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.util.UUID

data class RenameRoomRequest(
    @field:NotBlank @field:Size(max = Room.NAME_MAX_LENGTH)
    val name: String?,
)

data class HandOverRoomRequest(
    @field:NotNull
    val memberId: UUID?,
)

data class MuteRoomRequest(
    @field:NotNull
    val muted: Boolean?,
)

data class ChooseReminderRequest(
    @field:NotNull
    val reminder: Reminder?,
)
