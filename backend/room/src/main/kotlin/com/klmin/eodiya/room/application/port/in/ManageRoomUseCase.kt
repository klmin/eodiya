package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

/** 방장만 할 수 있는 일. */
interface ManageRoomUseCase {
    fun delete(roomId: UUID, requesterId: UUID)

    /** 참여자를 내보내고 초대 링크를 바꾼다. 그 사이 스스로 나갔어도 예전 링크로 돌아오지 못하게 링크는 바꾼다. */
    fun removeParticipant(roomId: UUID, memberId: UUID, requesterId: UUID): RoomDetailResult

    fun rename(roomId: UUID, name: String, requesterId: UUID): RoomDetailResult

    /** 넘긴 뒤에는 되돌릴 수 없다. 새 방장이 다시 넘겨야 한다. */
    fun handOver(roomId: UUID, memberId: UUID, requesterId: UUID): RoomDetailResult

    fun renewInviteCode(roomId: UUID, requesterId: UUID): RoomDetailResult
}
