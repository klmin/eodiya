package com.klmin.eodiya.chat.domain

import com.klmin.eodiya.common.error.DomainValidationException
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
) {
    companion object {
        const val TEXT_MAX_LENGTH = 1000

        fun send(id: UUID, roomId: UUID, seq: Long, senderId: UUID, text: String, now: Instant) = ChatMessage(id, roomId, seq, senderId, validateText(text), now)

        fun restore(id: UUID, roomId: UUID, seq: Long, senderId: UUID, text: String, sentAt: Instant) = ChatMessage(id, roomId, seq, senderId, text, sentAt)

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
