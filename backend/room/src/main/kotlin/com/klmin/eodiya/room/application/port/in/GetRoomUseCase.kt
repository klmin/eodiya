package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

interface GetRoomUseCase {
    /** 참여자만 볼 수 있다. */
    fun getRoom(roomId: UUID, memberId: UUID): RoomDetailResult

    /** 내가 참여한 방. 최근에 대화한 순서. */
    fun listMyRooms(query: ListMyRoomsQuery): RoomListResult
}
