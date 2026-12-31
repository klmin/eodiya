package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

interface EditMessageUseCase {
    /** 내가 보낸 글을 고치고 고친 메시지를 돌려준다. 알림은 다시 가지 않는다. 볼 수 없거나 지운 메시지면 MessageNotFoundException, 보낸 지 오래됐으면 ConflictException. */
    fun edit(command: EditMessageCommand): MessageResult
}

data class EditMessageCommand(val roomId: UUID, val seq: Long, val requesterId: UUID, val text: String) {
    override fun toString() = "EditMessageCommand(roomId=$roomId, seq=$seq)"
}
