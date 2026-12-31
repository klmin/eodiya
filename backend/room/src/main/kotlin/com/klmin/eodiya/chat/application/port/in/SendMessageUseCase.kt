package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

interface SendMessageUseCase {
    fun send(command: SendMessageCommand): MessageResult
}

/** replyToSeq 는 보낸 사람에게 보이는 메시지여야 한다. 아니면 MessageNotFoundException. photoId 는 저장소에 올리고 지울 목록에 적어 둔 사진이다. 메시지가 저장되면 목록에서 뺀다. */
data class SendMessageCommand(val roomId: UUID, val senderId: UUID, val text: String, val photoId: UUID? = null, val replyToSeq: Long? = null) {
    override fun toString() = "SendMessageCommand(roomId=$roomId, senderId=$senderId)"
}
