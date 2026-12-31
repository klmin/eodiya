package com.klmin.eodiya.chat.domain

import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.error.ForbiddenException
import java.time.Instant
import java.util.UUID

/** 방에 보낸 메시지. 생성은 send(새 메시지) / restore(저장된 메시지) 로만 한다. seq 는 방 안에서의 순서다. */
class ChatMessage private constructor(
    val id: UUID,
    val roomId: UUID,
    val seq: Long,
    val senderId: UUID,
    val text: String,
    val sentAt: Instant,
    val deleted: Boolean,
    /** 사진을 보낸 메시지면 그 사진의 이름. 이때 text 는 알림과 목록에 보일 말이다. */
    val photoId: UUID? = null,
    /** 답장이면 원래 메시지의 번호. 내용은 여기에 복사하지 않는다. */
    val replyToSeq: Long? = null,
) {
    /** 보낸 사람만 지운다. 내용은 남기지 않고 자리만 남긴다. 이미 지웠으면 그대로다. */
    fun delete(requesterId: UUID): ChatMessage {
        if (senderId != requesterId) throw ForbiddenException("내가 보낸 메시지만 지울 수 있습니다.")
        return if (deleted) this else ChatMessage(id, roomId, seq, senderId, "", sentAt, deleted = true)
    }

    companion object {
        const val TEXT_MAX_LENGTH = 1000
        const val PHOTO_TEXT = "📷 사진"

        fun send(id: UUID, roomId: UUID, seq: Long, senderId: UUID, text: String, now: Instant, photoId: UUID? = null, replyToSeq: Long? = null) = ChatMessage(id, roomId, seq, senderId, validateText(text), now, deleted = false, photoId, replyToSeq)

        fun restore(id: UUID, roomId: UUID, seq: Long, senderId: UUID, text: String, sentAt: Instant, deleted: Boolean, photoId: UUID?, replyToSeq: Long?) = ChatMessage(id, roomId, seq, senderId, text, sentAt, deleted, photoId, replyToSeq)

        private fun validateText(text: String): String {
            // PostgreSQL 은 NUL 문자를 저장하지 못한다
            val trimmed = text.replace("\u0000", "").trim()
            if (trimmed.isEmpty() || trimmed.length > TEXT_MAX_LENGTH) {
                throw DomainValidationException("메시지는 1~${TEXT_MAX_LENGTH}자여야 합니다.")
            }
            return trimmed
        }
    }
}
