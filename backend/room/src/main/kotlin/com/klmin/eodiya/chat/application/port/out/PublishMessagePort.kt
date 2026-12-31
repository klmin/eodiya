package com.klmin.eodiya.chat.application.port.out

import com.klmin.eodiya.chat.domain.ChatMessage
import java.util.UUID

interface PublishMessagePort {
    /** 새 메시지를 다른 서비스에 알린다. mentionedIds 는 메시지에서 부른 사람이고 recipientIds 에 없을 수도 있다. 메시지를 저장하는 트랜잭션 안에서 부른다. */
    fun publish(message: ChatMessage, roomName: String, senderNickname: String, recipientIds: List<UUID>, mentionedIds: Set<UUID>)

    /** 메시지를 지웠다고 알린다. 지우는 트랜잭션 안에서 부른다. */
    fun publishDeleted(message: ChatMessage)

    /** 메시지의 반응이 바뀌었다고 알린다. 바꾸는 트랜잭션 안에서 부른다. */
    fun publishReactionsChanged(roomId: UUID)

    /** 누가 새로 읽었다고 알린다. 읽은 곳을 올리는 트랜잭션 안에서 부른다. */
    fun publishRead(roomId: UUID)
}
