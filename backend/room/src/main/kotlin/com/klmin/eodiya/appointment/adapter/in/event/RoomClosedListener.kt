package com.klmin.eodiya.appointment.adapter.`in`.event

import com.klmin.eodiya.appointment.application.port.`in`.FollowAppointmentsUseCase
import com.klmin.eodiya.room.domain.RoomClosed
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class RoomClosedListener(private val followAppointmentsUseCase: FollowAppointmentsUseCase) {

    @EventListener
    fun onClosed(event: RoomClosed) = followAppointmentsUseCase.roomClosed(event.roomId)
}
