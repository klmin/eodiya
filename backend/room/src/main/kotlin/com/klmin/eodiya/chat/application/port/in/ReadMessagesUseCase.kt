package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

interface ReadMessagesUseCase {
    /** 들어온 뒤에 오간 메시지만 보인다. 나갔다 다시 들어오면 그때부터다. */
    fun list(query: ListMessagesQuery): MessageListResult

    /** 메시지 하나를 대화에서 읽는 것과 같은 규칙으로. 보이지 않으면 null. 지운 것과 차단한 사람의 것은 내용이 가려진 채로 온다. */
    fun find(roomId: UUID, seq: Long, memberId: UUID): MessageResult?

    /** 볼 수 있는 메시지 중 text 가 들어 있는 것. 지웠거나 내가 차단한 사람의 것은 있다는 것도 알리지 않는다. */
    fun search(query: SearchMessagesQuery): MessageListResult

    /** 볼 수 있는 사진만. 거르는 규칙은 search 와 같다. */
    fun listPhotos(query: ListPhotosQuery): MessageListResult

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

/** before 보다 앞의 것 중 최근 것부터. null 이면 가장 최근부터. */
data class SearchMessagesQuery(val roomId: UUID, val memberId: UUID, val text: String, val before: Long?, val size: Int = 20) {
    // 찾는 말도 대화의 내용이다
    override fun toString() = "SearchMessagesQuery(roomId=$roomId, memberId=$memberId)"

    companion object {
        const val TEXT_MAX_LENGTH = 50
    }
}

/** before 보다 앞의 것 중 최근 것부터. null 이면 가장 최근부터. */
data class ListPhotosQuery(val roomId: UUID, val memberId: UUID, val before: Long?, val size: Int = 12)

sealed interface MessageCursor {
    /** seq 보다 앞의 것 중 최근 것부터. null 이면 가장 최근부터. */
    data class Before(val seq: Long?) : MessageCursor

    /** seq 보다 뒤의 것을 순서대로. */
    data class After(val seq: Long) : MessageCursor
}
