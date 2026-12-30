package com.klmin.eodiya.push.application.port.`in`

import com.klmin.eodiya.chat.domain.MessageSent

interface NotifyMessageUseCase {
    /** 이 메시지를 볼 수 있는 지금의 참여자에게 알린다. 보낸 사람은 뺀다. */
    fun messageSent(message: MessageSent)
}
