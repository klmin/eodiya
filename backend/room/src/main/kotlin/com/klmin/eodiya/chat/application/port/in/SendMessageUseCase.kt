package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

interface SendMessageUseCase {
    /** 같은 requestId 로 이미 보냈으면 새로 보내지 않고 그 메시지를 돌려준다. */
    fun send(command: SendMessageCommand): MessageResult
}

/** replyToSeq 는 보낸 사람에게 보이는 메시지여야 한다. 아니면 MessageNotFoundException. photoId 는 저장소에 올리고 지울 목록에 적어 둔 사진이다. 메시지가 저장되면 목록에서 뺀다.
 * automatic 은 보낸 사람이 지금 한 말이 아니라는 뜻이다. 그 사람이 방을 읽은 것으로 치지 않고, 그 사람에게도 알린다. */
data class SendMessageCommand(val roomId: UUID, val senderId: UUID, val text: String, val photoId: UUID? = null, val replyToSeq: Long? = null, val requestId: UUID? = null, val automatic: Boolean = false) {
    override fun toString() = "SendMessageCommand(roomId=$roomId, senderId=$senderId)"
}
