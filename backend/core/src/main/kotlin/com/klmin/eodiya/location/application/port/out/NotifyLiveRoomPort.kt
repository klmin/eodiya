package com.klmin.eodiya.location.application.port.out

import java.util.UUID

interface NotifyLiveRoomPort {
    /** 방이 바뀌었다고 모든 서버에 알린다. 위치는 싣지 않고, 받은 쪽이 새로 읽어 권한대로 내보낸다. */
    fun changed(roomId: UUID)
}
