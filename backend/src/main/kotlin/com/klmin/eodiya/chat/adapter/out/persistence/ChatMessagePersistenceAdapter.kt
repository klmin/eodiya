package com.klmin.eodiya.chat.adapter.out.persistence

import com.klmin.eodiya.chat.application.port.out.ChatMessagePort
import com.klmin.eodiya.chat.domain.ChatMessage
import jakarta.persistence.EntityManager
import org.springframework.data.domain.Limit
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

@Component
internal class ChatMessagePersistenceAdapter(
    private val repository: ChatMessageJpaRepository,
    private val entityManager: EntityManager,
) : ChatMessagePort {

    // id 를 앱이 만들어서 repository.save() 는 먼저 SELECT 를 한다. 새 메시지가 확실하므로 바로 persist 한다
    override fun save(message: ChatMessage) = entityManager.persist(
        with(message) { ChatMessageJpaEntity(id, roomId, seq, senderId, text, sentAt) },
    )

    override fun findLatestSeq(roomId: UUID): Long? = repository.findLatestSeq(roomId)

    override fun findBefore(roomId: UUID, seq: Long?, since: Instant, limit: Int): List<ChatMessage> = repository.findBefore(roomId, seq ?: Long.MAX_VALUE, since, Limit.of(limit)).map { it.toDomain() }

    override fun findAfter(roomId: UUID, seq: Long, since: Instant, limit: Int): List<ChatMessage> = repository.findAfter(roomId, seq, since, Limit.of(limit)).map { it.toDomain() }

    private fun ChatMessageJpaEntity.toDomain() = ChatMessage.restore(id, roomId, seq, senderId, text, sentAt)
}
