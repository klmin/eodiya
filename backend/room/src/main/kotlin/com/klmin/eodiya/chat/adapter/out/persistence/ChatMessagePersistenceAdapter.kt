package com.klmin.eodiya.chat.adapter.out.persistence

import com.klmin.eodiya.chat.application.port.out.ChatMessagePort
import com.klmin.eodiya.chat.domain.ChatMessage
import com.klmin.eodiya.common.jooq.tables.records.ChatMessagesRecord
import com.klmin.eodiya.common.jooq.tables.references.CHAT_MESSAGES
import jakarta.persistence.EntityManager
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.jooq.impl.DSL.row
import org.springframework.data.domain.Limit
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class ChatMessagePersistenceAdapter(
    private val repository: ChatMessageJpaRepository,
    private val entityManager: EntityManager,
    private val dsl: DSLContext,
) : ChatMessagePort {

    // id 를 앱이 만들어서 repository.save() 는 먼저 SELECT 를 한다. 새 메시지가 확실하므로 바로 persist 한다
    override fun save(message: ChatMessage) = entityManager.persist(
        with(message) { ChatMessageJpaEntity(id, roomId, seq, senderId, text, sentAt, deleted, photoId, replyToSeq, requestId, edited) },
    )

    override fun find(roomId: UUID, seq: Long): ChatMessage? = repository.findByRoomIdAndSeq(roomId, seq)?.toDomain()

    override fun findRequested(roomId: UUID, senderId: UUID, requestId: UUID): ChatMessage? = repository.findByRoomIdAndSenderIdAndRequestId(roomId, senderId, requestId)?.toDomain()

    override fun findAll(roomId: UUID, seqs: Collection<Long>): List<ChatMessage> = if (seqs.isEmpty()) emptyList() else repository.findByRoomIdAndSeqIn(roomId, seqs).map { it.toDomain() }

    override fun findEach(seqs: Map<UUID, Long>): List<ChatMessage> = with(CHAT_MESSAGES) {
        if (seqs.isEmpty()) return emptyList()
        dsl.selectFrom(this).where(row(ROOM_ID, SEQ).`in`(seqs.map { (roomId, seq) -> row(roomId, seq) })).fetch { it.toDomain() }
    }

    override fun update(message: ChatMessage) = checkNotNull(repository.findByIdOrNull(message.id)) { "message not found: ${message.id}" }.update(message.text, message.deleted, message.photoId, message.replyToSeq, message.edited)

    override fun findBefore(roomId: UUID, before: Long?, after: Long, limit: Int): List<ChatMessage> = repository.findBefore(roomId, before ?: Long.MAX_VALUE, after, Limit.of(limit)).map { it.toDomain() }

    override fun findAfter(roomId: UUID, after: Long, limit: Int): List<ChatMessage> = repository.findAfter(roomId, after, Limit.of(limit)).map { it.toDomain() }

    override fun search(roomId: UUID, text: String, excludedSenderIds: Collection<UUID>, before: Long?, after: Long, limit: Int): List<ChatMessage> = findLatest(roomId, excludedSenderIds, before, after, limit, CHAT_MESSAGES.TEXT.containsIgnoreCase(text))

    override fun findPhotos(roomId: UUID, excludedSenderIds: Collection<UUID>, before: Long?, after: Long, limit: Int): List<ChatMessage> = findLatest(roomId, excludedSenderIds, before, after, limit, CHAT_MESSAGES.PHOTO_ID.isNotNull)

    // id 는 만든 순서대로 커진다(UUIDv7)
    override fun findSent(senderId: UUID, after: UUID?, limit: Int): List<ChatMessage> = with(CHAT_MESSAGES) {
        dsl.selectFrom(this)
            .where(SENDER_ID.eq(senderId), DELETED.isFalse, after?.let(ID::gt) ?: DSL.noCondition())
            .orderBy(ID)
            .limit(limit)
            .fetch { it.toDomain() }
    }

    private fun findLatest(roomId: UUID, excludedSenderIds: Collection<UUID>, before: Long?, after: Long, limit: Int, condition: Condition): List<ChatMessage> = with(CHAT_MESSAGES) {
        dsl.selectFrom(this)
            .where(ROOM_ID.eq(roomId), SEQ.gt(after), SEQ.lt(before ?: Long.MAX_VALUE), DELETED.isFalse, SENDER_ID.notIn(excludedSenderIds), condition)
            .orderBy(SEQ.desc())
            .limit(limit)
            .fetch { it.toDomain() }
    }

    private fun ChatMessagesRecord.toDomain() = ChatMessage.restore(id, roomId, seq, senderId, text, sentAt.toInstant(), deleted!!, photoId, replyToSeq, requestId, edited!!)

    private fun ChatMessageJpaEntity.toDomain() = ChatMessage.restore(id, roomId, seq, senderId, text, sentAt, deleted, photoId, replyToSeq, requestId, edited)
}
