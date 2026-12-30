package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

/** 방장만 할 수 있는 일. */
interface ManageRoomUseCase {
    fun delete(roomId: UUID, requesterId: UUID)

    /** 참여자를 내보내고 초대 링크를 바꾼다. 이미 나간 사람이면 아무것도 바꾸지 않는다. */
    fun removeParticipant(roomId: UUID, memberId: UUID, requesterId: UUID): RoomDetailResult

    fun renewInviteCode(roomId: UUID, requesterId: UUID): RoomDetailResult
}
