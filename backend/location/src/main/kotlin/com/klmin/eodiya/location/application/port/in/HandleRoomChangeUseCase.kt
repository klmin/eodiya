package com.klmin.eodiya.location.application.port.`in`

import com.klmin.eodiya.location.domain.Participant
import java.util.UUID

interface HandleRoomChangeUseCase {
    /** 참여자나 메시지처럼 보고 있는 사람에게 알려야 할 것이 바뀌었다. */
    fun changed(roomId: UUID)

    /** 끝난 참여에서 켠 공유와 위치를 지우고, 남은 사람에게 알린다. 다시 들어와 새로 켠 것은 두므로 늦게 또는 두 번 와도 된다. */
    fun left(roomId: UUID, participants: List<Participant>)
}
