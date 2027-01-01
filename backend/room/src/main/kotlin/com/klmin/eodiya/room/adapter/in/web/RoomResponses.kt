package com.klmin.eodiya.room.adapter.`in`.web

import com.klmin.eodiya.room.application.port.`in`.InvitationResult
import com.klmin.eodiya.room.application.port.`in`.RoomDetailResult
import com.klmin.eodiya.room.domain.Reminder
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import java.util.UUID

data class RoomResponse(
    @field:Schema(requiredMode = REQUIRED) val id: UUID,
    @field:Schema(requiredMode = REQUIRED) val name: String,
    @field:Schema(requiredMode = REQUIRED) val ownerId: UUID,
    @field:Schema(requiredMode = REQUIRED) val inviteCode: String,
    @field:Schema(requiredMode = REQUIRED) val participants: List<ParticipantResponse>,
    @field:Schema(requiredMode = REQUIRED, description = "내가 이 방의 알림을 껐는지") val muted: Boolean,
    @field:Schema(requiredMode = REQUIRED, description = "이 방의 약속을 나에게 얼마 전에 알릴지") val reminder: Reminder,
) {
    companion object {
        fun from(result: RoomDetailResult) = with(result.room) {
            RoomResponse(
                id,
                name,
                ownerId,
                inviteCode.value,
                participants.map { ParticipantResponse(it.memberId, result.nicknames.getValue(it.memberId), it.memberId in result.blockedIds) },
                result.muted,
                result.reminder,
            )
        }
    }
}

data class ParticipantResponse(
    @field:Schema(requiredMode = REQUIRED) val memberId: UUID,
    @field:Schema(requiredMode = REQUIRED) val nickname: String,
    @field:Schema(requiredMode = REQUIRED, description = "내가 차단했는지") val blocked: Boolean,
)

data class InvitationResponse(
    @field:Schema(requiredMode = REQUIRED) val roomName: String,
    @field:Schema(requiredMode = REQUIRED) val ownerNickname: String,
    @field:Schema(requiredMode = REQUIRED) val participantCount: Int,
) {
    companion object {
        fun from(result: InvitationResult) = with(result) { InvitationResponse(roomName, ownerNickname, participantCount) }
    }
}
