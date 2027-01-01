package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

interface RemoveMessageUseCase {
    /** 운영자가 누구의 메시지든 내용을 지운다. 보낸 사람이 지운 것과 똑같이 보인다. 이미 지웠으면 그대로다. */
    fun remove(roomId: UUID, seq: Long)
}
