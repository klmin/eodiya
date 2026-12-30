package com.klmin.eodiya.room.application.port.`in`

interface OpenRoomUseCase {
    fun open(command: OpenRoomCommand): RoomDetailResult
}
