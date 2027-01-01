package com.klmin.eodiya.chat.application.port.out

import com.klmin.eodiya.chat.domain.ChatMessage
import java.util.UUID

interface ChatMessagePort {
    fun save(message: ChatMessage)

    fun find(roomId: UUID, seq: Long): ChatMessage?

    /** 이 사람이 이 requestId 로 이미 보낸 메시지. */
    fun findRequested(roomId: UUID, senderId: UUID, requestId: UUID): ChatMessage?

    fun findAll(roomId: UUID, seqs: Collection<Long>): List<ChatMessage>

    /** 방마다 하나씩. seqs 는 방 id 마다 메시지의 번호다. */
    fun findEach(seqs: Map<UUID, Long>): List<ChatMessage>

    /** find 로 읽은 메시지의 바뀐 값을 반영한다. */
    fun update(message: ChatMessage)

    /** after 뒤이고 before 앞인 것을 최근 것부터 */
    fun findBefore(roomId: UUID, before: Long?, after: Long, limit: Int): List<ChatMessage>

    /** findBefore 와 같은 범위에서 text 가 들어 있는 것을 최근 것부터. 대소문자는 가리지 않는다. 지운 것과 excludedSenderIds 가 보낸 것은 뺀다. */
    fun search(roomId: UUID, text: String, excludedSenderIds: Collection<UUID>, before: Long?, after: Long, limit: Int): List<ChatMessage>

    /** search 와 같은 범위에서 사진을 보낸 것을 최근 것부터. */
    fun findPhotos(roomId: UUID, excludedSenderIds: Collection<UUID>, before: Long?, after: Long, limit: Int): List<ChatMessage>

    /** 오래된 것부터 */
    fun findAfter(roomId: UUID, after: Long, limit: Int): List<ChatMessage>

    /** 보낸 사람이 지우지 않은 것을 방과 상관없이, after 뒤의 것부터 보낸 순서대로. */
    fun findSent(senderId: UUID, after: UUID?, limit: Int): List<ChatMessage>
}
