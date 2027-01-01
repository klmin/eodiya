package com.klmin.eodiya.chat.application.port.`in`

import com.klmin.eodiya.chat.domain.ChatMessage
import java.util.UUID

interface ListSentMessagesUseCase {
    /** 이 회원이 보낸 메시지를 오래된 것부터. 나간 방의 것도 본인이 쓴 것이라 나온다. 지운 것은 남은 내용이 없어 뺀다. */
    fun listSent(query: ListSentMessagesQuery): SentMessageListResult
}

/** cursor 보다 뒤의 것부터. null 이면 처음부터. */
data class ListSentMessagesQuery(val senderId: UUID, val cursor: UUID?, val size: Int = 200)

data class SentMessageListResult(val messages: List<ChatMessage>, val nextCursor: UUID?)
