package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

interface DeleteMessageUseCase {
    /** 내가 보낸 메시지의 내용을 모두에게서 지운다. 이미 지웠으면 그대로다. 볼 수 없는 메시지는 없는 것으로 답한다. */
    fun delete(roomId: UUID, seq: Long, requesterId: UUID)
}
