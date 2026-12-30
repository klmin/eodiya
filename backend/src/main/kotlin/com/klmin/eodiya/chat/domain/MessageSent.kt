package com.klmin.eodiya.chat.domain

import java.util.UUID

/** text 는 푸시 알림에만 쓴다. */
data class MessageSent(val roomId: UUID, val seq: Long, val senderId: UUID, val text: String) {
    override fun toString() = "MessageSent(roomId=$roomId, seq=$seq)"
}
