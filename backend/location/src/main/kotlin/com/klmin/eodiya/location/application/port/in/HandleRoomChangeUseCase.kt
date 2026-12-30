package com.klmin.eodiya.location.application.port.`in`

import java.util.UUID

interface HandleRoomChangeUseCase {
    /** 참여자나 메시지처럼 보고 있는 사람에게 알려야 할 것이 바뀌었다. */
    fun changed(roomId: UUID)

    /** 나간 사람의 공유와 위치를 지우고, 남은 사람에게 알린다. */
    fun left(roomId: UUID, memberIds: List<UUID>)
}
