package com.klmin.eodiya.push.application.port.`in`

import java.util.UUID

interface NotifyMessageUseCase {
    /** 받을 사람이 지금 로그인해 둔 기기에 새 메시지를 알린다. */
    fun notify(command: NotifyMessageCommand)
}

data class NotifyMessageCommand(
    val roomId: UUID,
    val roomName: String,
    val senderNickname: String,
    val preview: String,
    val recipientIds: List<UUID>,
    /** 메시지에서 부른 사람. 방의 알림을 꺼서 recipientIds 에 없는 사람도 있다. */
    val mentionedIds: List<UUID>,
) {
    override fun toString() = "NotifyMessageCommand(roomId=$roomId)"
}
