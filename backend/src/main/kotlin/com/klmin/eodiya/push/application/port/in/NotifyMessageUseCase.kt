package com.klmin.eodiya.push.application.port.`in`

import java.util.UUID

interface NotifyMessageUseCase {
    /** 보낸 사람을 뺀 지금의 참여자에게 알린다. */
    fun messageSent(roomId: UUID, senderId: UUID, text: String)
}
