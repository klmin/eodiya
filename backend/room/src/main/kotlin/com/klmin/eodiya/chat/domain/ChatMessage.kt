package com.klmin.eodiya.chat.domain

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.error.ForbiddenException
import java.time.Duration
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
    /** 화면이 보낼 때마다 만든 id. 같은 사람이 같은 id 로 다시 보낸 것은 같은 메시지다. */
    val requestId: UUID? = null,
    /** 보낸 뒤에 고쳤다. */
    val edited: Boolean = false,
) {
    /** 보낸 사람만 지운다. 내용은 남기지 않고 자리만 남긴다. 이미 지웠으면 그대로다. 늦게 온 다시 보내기가 되살리지 않게 requestId 는 남긴다. */
    fun delete(requesterId: UUID): ChatMessage {
        if (senderId != requesterId) throw ForbiddenException("내가 보낸 메시지만 지울 수 있습니다.")
        return remove()
    }

    /** 운영자는 누구의 것이든 지운다. 보낸 사람이 지운 것과 똑같이 남는다. */
    fun remove(): ChatMessage = if (deleted) this else ChatMessage(id, roomId, seq, senderId, "", sentAt, deleted = true, requestId = requestId)

    /** 보낸 사람만, 보낸 지 얼마 되지 않은 글만 고친다. 고치기 전의 글은 남기지 않는다. 같은 글이면 그대로다. */
    fun edit(requesterId: UUID, text: String, now: Instant): ChatMessage {
        if (senderId != requesterId) throw ForbiddenException("내가 보낸 메시지만 고칠 수 있습니다.")
        if (deleted || photoId != null) throw DomainValidationException("글만 고칠 수 있습니다.")
        val changed = validateText(text)
        if (changed == this.text) return this
        if (sentAt + EDITABLE_FOR <= now) throw ConflictException("보낸 지 ${EDITABLE_FOR.toMinutes()}분이 지나 고칠 수 없습니다.")
        return ChatMessage(id, roomId, seq, senderId, changed, sentAt, deleted, photoId, replyToSeq, requestId, edited = true)
    }

    /**
     * nicknames 가운데 이 글이 @닉네임 으로 부른 사람. 메일 주소가 아니게 @ 는 맨 앞이나 빈칸 뒤에 있어야 한다.
     * "@민수야" 처럼 말이 이어져도 된다. "민" 과 "민수" 가 다 맞으면 긴 쪽이고, 닉네임이 같으면 모두다.
     */
    fun mentioned(nicknames: Map<UUID, String>): Set<UUID> = text.indices
        .filter { text[it] == '@' && (it == 0 || text[it - 1].isWhitespace()) }
        .mapNotNull { at -> nicknames.values.filter { text.startsWith(it, at + 1) }.maxByOrNull { it.length } }
        .flatMapTo(mutableSetOf()) { called -> nicknames.filterValues { it == called }.keys }

    companion object {
        const val TEXT_MAX_LENGTH = 1000
        const val PHOTO_TEXT = "📷 사진"
        val EDITABLE_FOR: Duration = Duration.ofMinutes(15)

        fun send(id: UUID, roomId: UUID, seq: Long, senderId: UUID, text: String, now: Instant, photoId: UUID? = null, replyToSeq: Long? = null, requestId: UUID? = null) = ChatMessage(id, roomId, seq, senderId, validateText(text), now, deleted = false, photoId, replyToSeq, requestId)

        fun restore(id: UUID, roomId: UUID, seq: Long, senderId: UUID, text: String, sentAt: Instant, deleted: Boolean, photoId: UUID?, replyToSeq: Long?, requestId: UUID?, edited: Boolean) = ChatMessage(id, roomId, seq, senderId, text, sentAt, deleted, photoId, replyToSeq, requestId, edited)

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
