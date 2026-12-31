package com.klmin.eodiya.chat.application.port.`in`

import com.klmin.eodiya.chat.domain.ChatMessage

/** blocked 면 보는 사람이 차단한 사람의 메시지다. 내용을 내보내지 않는다. */
data class MessageResult(val message: ChatMessage, val senderNickname: String, val blocked: Boolean = false, val replyTo: MessageResult? = null)

/** messages 는 항상 오래된 것부터. nextCursor 는 같은 방향으로 더 있을 때만 있다. deletedMessageCount 는 읽은 시점까지 방에서 지운 수다. */
data class MessageListResult(val messages: List<MessageResult>, val nextCursor: Long?, val deletedMessageCount: Long)
