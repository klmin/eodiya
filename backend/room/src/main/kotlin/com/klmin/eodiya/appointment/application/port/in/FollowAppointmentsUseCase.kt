package com.klmin.eodiya.appointment.application.port.`in`

import java.util.UUID

/** 사람이 시키지 않아도 하는 일. */
interface FollowAppointmentsUseCase {
    /** 알릴 때가 된 약속 하나를 그때를 고른 사람에게 알린다. 알릴 것이 없으면 false. 여러 서버가 같이 불러도 한 번만 알린다. */
    fun remindNext(): Boolean

    /** 끝난 되풀이 약속 하나를 다음 것으로 넘긴다. 마지막이었으면 지운다. 넘길 것이 없으면 false. */
    fun repeatNext(): Boolean

    /** 끝난 약속을 지운다. 되풀이하는 것은 남긴다. */
    fun forgetOver()

    /** 방이 없어졌다. */
    fun roomClosed(roomId: UUID)
}
