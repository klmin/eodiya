package com.klmin.eodiya.room.application.port.`in`

import com.klmin.eodiya.room.domain.Reminder
import java.util.UUID

interface ChooseReminderUseCase {
    /** 이 방의 약속을 얼마 전에 알릴지 고른다. 나에게만 해당하고 다른 참여자에게 알리지 않는다. */
    fun setReminder(roomId: UUID, memberId: UUID, reminder: Reminder)
}
