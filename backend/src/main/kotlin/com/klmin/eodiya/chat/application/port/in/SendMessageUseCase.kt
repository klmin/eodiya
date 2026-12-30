package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

interface SendMessageUseCase {
    fun send(command: SendMessageCommand): MessageResult
}

data class SendMessageCommand(val roomId: UUID, val senderId: UUID, val text: String) {
    override fun toString() = "SendMessageCommand(roomId=$roomId, senderId=$senderId)"
}
