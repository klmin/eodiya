package com.klmin.eodiya.chat.application.port.`in`

import com.klmin.eodiya.chat.domain.ChatMessage

data class MessageResult(val message: ChatMessage, val senderNickname: String)

/** messages 는 항상 오래된 것부터. nextCursor 는 같은 방향으로 더 있을 때만 있다. */
data class MessageListResult(val messages: List<MessageResult>, val nextCursor: Long?)
