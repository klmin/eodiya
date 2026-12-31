package com.klmin.eodiya.appointment.application.port.`in`

import java.util.UUID

/** 사람이 시키지 않아도 하는 일. */
interface FollowAppointmentsUseCase {
    /** 곧 시작하는 약속 하나를 알린다. 알릴 것이 없으면 false. 여러 서버가 같이 불러도 한 번만 알린다. */
    fun remindNext(): Boolean

    /** 끝난 약속을 지운다. */
    fun forgetOver()

    /** 방이 없어졌다. */
    fun roomClosed(roomId: UUID)
}
