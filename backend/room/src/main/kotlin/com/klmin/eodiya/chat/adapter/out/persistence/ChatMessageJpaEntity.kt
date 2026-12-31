package com.klmin.eodiya.chat.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "chat_messages")
internal class ChatMessageJpaEntity(id: UUID, roomId: UUID, seq: Long, senderId: UUID, text: String, sentAt: Instant, deleted: Boolean, photoId: UUID?, replyToSeq: Long?, requestId: UUID?, edited: Boolean) {

    @Id
    var id: UUID = id
        protected set

    @Column(name = "room_id", nullable = false)
    var roomId: UUID = roomId
        protected set

    @Column(nullable = false)
    var seq: Long = seq
        protected set

    @Column(name = "sender_id", nullable = false)
    var senderId: UUID = senderId
        protected set

    @Column(nullable = false, length = 1000)
    var text: String = text
        protected set

    @Column(name = "sent_at", nullable = false)
    var sentAt: Instant = sentAt
        protected set

    @Column(nullable = false)
    var deleted: Boolean = deleted
        protected set

    @Column(name = "photo_id")
    var photoId: UUID? = photoId
        protected set

    @Column(name = "reply_to_seq")
    var replyToSeq: Long? = replyToSeq
        protected set

    @Column(name = "request_id")
    var requestId: UUID? = requestId
        protected set

    @Column(nullable = false)
    var edited: Boolean = edited
        protected set

    fun update(text: String, deleted: Boolean, photoId: UUID?, replyToSeq: Long?, edited: Boolean) {
        this.text = text
        this.deleted = deleted
        this.photoId = photoId
        this.replyToSeq = replyToSeq
        this.edited = edited
    }
}
