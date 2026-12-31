package com.klmin.eodiya.chat.application.port.`in`

import com.klmin.eodiya.chat.domain.ChatMessage
import com.klmin.eodiya.chat.domain.Reaction

/** blocked 면 보는 사람이 차단한 사람의 메시지다. 내용을 내보내지 않는다. */
data class MessageResult(val message: ChatMessage, val senderNickname: String, val blocked: Boolean = false, val replyTo: MessageResult? = null, val reactions: List<ReactionResult> = emptyList()) {
    /** 이 사람에게 내용을 보여 주지 않는 메시지. */
    val hidden get() = blocked || message.deleted
}

/** 같은 반응을 한 사람들. mine 은 보는 사람도 했는지. 보는 사람이 차단한 사람은 빠져 있다. */
data class ReactionResult(val reaction: Reaction, val nicknames: List<String>, val mine: Boolean)

/** messages 는 항상 오래된 것부터. nextCursor 는 같은 방향으로 더 있을 때만 있다. deletedMessageCount 는 읽은 시점까지 방에서 지운 수, reactionChangeCount 는 반응이나 글이 바뀐 횟수다. */
data class MessageListResult(val messages: List<MessageResult>, val nextCursor: Long?, val deletedMessageCount: Long, val reactionChangeCount: Long)
