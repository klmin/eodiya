package com.klmin.eodiya.chat.application.port.out

import com.klmin.eodiya.chat.domain.ChatMessage
import java.time.Instant
import java.util.UUID

interface ChatMessagePort {
    fun save(message: ChatMessage)

    fun findLatestSeq(roomId: UUID): Long?

    /** 최근 것부터 */
    fun findBefore(roomId: UUID, seq: Long?, since: Instant, limit: Int): List<ChatMessage>

    /** 오래된 것부터 */
    fun findAfter(roomId: UUID, seq: Long, since: Instant, limit: Int): List<ChatMessage>
}
