package com.klmin.eodiya.chat.application.port.out

import com.klmin.eodiya.chat.domain.ChatMessage
import java.util.UUID

interface ChatMessagePort {
    fun save(message: ChatMessage)

    fun find(roomId: UUID, seq: Long): ChatMessage?

    fun findAll(roomId: UUID, seqs: Collection<Long>): List<ChatMessage>

    /** find 로 읽은 메시지의 바뀐 값을 반영한다. */
    fun update(message: ChatMessage)

    /** after 뒤이고 before 앞인 것을 최근 것부터 */
    fun findBefore(roomId: UUID, before: Long?, after: Long, limit: Int): List<ChatMessage>

    /** 오래된 것부터 */
    fun findAfter(roomId: UUID, after: Long, limit: Int): List<ChatMessage>
}
