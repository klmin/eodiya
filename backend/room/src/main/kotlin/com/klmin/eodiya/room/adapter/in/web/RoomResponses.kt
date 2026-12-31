package com.klmin.eodiya.room.adapter.`in`.web

import com.klmin.eodiya.room.application.port.`in`.InvitationResult
import com.klmin.eodiya.room.application.port.`in`.RoomDetailResult
import com.klmin.eodiya.room.application.port.`in`.RoomListResult
import com.klmin.eodiya.room.application.port.`in`.RoomSummaryResult
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import java.time.Instant
import java.util.UUID

data class RoomResponse(
    @field:Schema(requiredMode = REQUIRED) val id: UUID,
    @field:Schema(requiredMode = REQUIRED) val name: String,
    @field:Schema(requiredMode = REQUIRED) val ownerId: UUID,
    @field:Schema(requiredMode = REQUIRED) val inviteCode: String,
    @field:Schema(requiredMode = REQUIRED) val participants: List<ParticipantResponse>,
    @field:Schema(requiredMode = REQUIRED, description = "내가 이 방의 알림을 껐는지") val muted: Boolean,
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
            )
        }
    }
}

data class ParticipantResponse(
    @field:Schema(requiredMode = REQUIRED) val memberId: UUID,
    @field:Schema(requiredMode = REQUIRED) val nickname: String,
    @field:Schema(requiredMode = REQUIRED, description = "내가 차단했는지") val blocked: Boolean,
)

data class RoomSummaryResponse(
    @field:Schema(requiredMode = REQUIRED) val id: UUID,
    @field:Schema(requiredMode = REQUIRED) val name: String,
    @field:Schema(requiredMode = REQUIRED) val participantCount: Int,
    @field:Schema(requiredMode = REQUIRED) val unreadCount: Long,
    @field:Schema(requiredMode = REQUIRED, description = "마지막 메시지를 보낸 때. 없으면 방을 만든 때") val lastActiveAt: Instant,
    @field:Schema(requiredMode = REQUIRED, description = "내가 이 방의 알림을 껐는지") val muted: Boolean,
) {
    companion object {
        fun from(result: RoomSummaryResult) = with(result) { RoomSummaryResponse(room.id, room.name, room.participants.size, unreadCount, room.lastActiveAt, muted) }
    }
}

data class RoomListResponse(
    @field:Schema(requiredMode = REQUIRED) val rooms: List<RoomSummaryResponse>,
    @field:Schema(types = ["string", "null"]) val nextCursor: String?,
) {
    companion object {
        fun from(result: RoomListResult) = RoomListResponse(result.rooms.map(RoomSummaryResponse::from), result.nextCursor?.toString())
    }
}

data class InvitationResponse(
    @field:Schema(requiredMode = REQUIRED) val roomName: String,
    @field:Schema(requiredMode = REQUIRED) val ownerNickname: String,
    @field:Schema(requiredMode = REQUIRED) val participantCount: Int,
) {
    companion object {
        fun from(result: InvitationResult) = with(result) { InvitationResponse(roomName, ownerNickname, participantCount) }
    }
}
