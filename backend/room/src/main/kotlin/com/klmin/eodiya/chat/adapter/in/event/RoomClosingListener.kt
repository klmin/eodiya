package com.klmin.eodiya.chat.adapter.`in`.event

import com.klmin.eodiya.chat.application.port.`in`.DiscardPhotosUseCase
import com.klmin.eodiya.room.domain.RoomClosed
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class RoomClosingListener(private val discardPhotosUseCase: DiscardPhotosUseCase) {

    @EventListener
    fun onClosed(event: RoomClosed) = discardPhotosUseCase.roomClosing(event.roomId)
}
