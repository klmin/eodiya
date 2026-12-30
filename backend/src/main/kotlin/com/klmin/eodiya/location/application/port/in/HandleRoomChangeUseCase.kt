package com.klmin.eodiya.location.application.port.`in`

import java.util.UUID

interface HandleRoomChangeUseCase {
    /** 예전에 켜 둔 공유가 남아 있어도 새로 들어오면 꺼짐에서 시작한다. */
    fun joining(roomId: UUID, memberId: UUID)

    fun joined(roomId: UUID)

    fun left(roomId: UUID, memberIds: List<UUID>)
}
