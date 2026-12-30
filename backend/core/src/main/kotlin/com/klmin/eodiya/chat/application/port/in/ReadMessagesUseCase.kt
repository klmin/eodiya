package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

interface ReadMessagesUseCase {
    /** 들어온 뒤에 오간 메시지만 보인다. 나갔다 다시 들어오면 그때부터다. */
    fun list(query: ListMessagesQuery): MessageListResult

    /** 방의 마지막 메시지 번호. 메시지가 없으면 0. */
    fun getLatestSeq(roomId: UUID): Long

    /** seq 까지 읽었다고 남긴다. */
    fun markRead(roomId: UUID, memberId: UUID, seq: Long)
}

data class ListMessagesQuery(val roomId: UUID, val memberId: UUID, val cursor: MessageCursor, val size: Int) {
    init {
        require(size in 1..MAX_SIZE) { "size must be between 1 and $MAX_SIZE" }
    }

    companion object {
        const val MAX_SIZE = 100
    }
}

sealed interface MessageCursor {
    /** seq 보다 앞의 것 중 최근 것부터. null 이면 가장 최근부터. */
    data class Before(val seq: Long?) : MessageCursor

    /** seq 보다 뒤의 것을 순서대로. */
    data class After(val seq: Long) : MessageCursor
}
