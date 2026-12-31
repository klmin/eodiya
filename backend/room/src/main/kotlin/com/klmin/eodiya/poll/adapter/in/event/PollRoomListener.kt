package com.klmin.eodiya.poll.adapter.`in`.event

import com.klmin.eodiya.poll.application.port.`in`.PollUseCase
import com.klmin.eodiya.room.domain.RoomClosed
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class PollRoomListener(private val pollUseCase: PollUseCase) {

    @EventListener
    fun onClosed(event: RoomClosed) = pollUseCase.roomClosed(event.roomId)
}
