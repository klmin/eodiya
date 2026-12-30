package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

interface JoinRoomUseCase {
    fun getInvitation(inviteCode: String): InvitationResult

    fun join(inviteCode: String, memberId: UUID): RoomDetailResult
}
