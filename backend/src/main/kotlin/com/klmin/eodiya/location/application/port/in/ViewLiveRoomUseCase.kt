package com.klmin.eodiya.location.application.port.`in`

import com.klmin.eodiya.location.domain.LiveRoom
import com.klmin.eodiya.location.domain.LiveView
import java.util.UUID

interface ViewLiveRoomUseCase {
    fun view(roomId: UUID, viewerId: UUID): LiveView

    /** 여러 사람에게 한 번에 보낼 때 쓴다. 보는 사람마다 LiveRoom.viewedBy 로 걸러서 내보낸다. */
    fun snapshot(roomId: UUID): LiveRoom
}
