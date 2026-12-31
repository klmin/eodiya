package com.klmin.eodiya.chat.adapter.`in`.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.klmin.eodiya.chat.application.port.`in`.MessageListResult
import com.klmin.eodiya.chat.application.port.`in`.MessageResult
import com.klmin.eodiya.chat.application.port.`in`.ReactionResult
import com.klmin.eodiya.chat.application.port.`in`.SearchMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.domain.ChatMessage
import com.klmin.eodiya.chat.domain.Reaction
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class SendMessageRequest(
    @field:NotBlank @field:Size(max = ChatMessage.TEXT_MAX_LENGTH)
    val text: String?,
    @field:Positive
    @field:Schema(types = ["integer", "null"], format = "int64", description = "답장할 메시지의 번호. 내가 볼 수 없는 메시지면 404")
    val replyToSeq: Long? = null,
    @field:Schema(types = ["string", "null"], format = "uuid", description = "보낼 때마다 새로 만든 id. 응답을 받지 못해 같은 id 로 다시 보내면 새로 남기지 않고 앞의 메시지를 돌려준다")
    val requestId: UUID? = null,
) {
    fun toCommand(roomId: UUID, senderId: UUID) = SendMessageCommand(roomId, senderId, text!!, replyToSeq = replyToSeq, requestId = requestId)

    override fun toString() = "SendMessageRequest(****)"
}

data class EditMessageRequest(
    @field:NotBlank @field:Size(max = ChatMessage.TEXT_MAX_LENGTH)
    val text: String?,
) {
    override fun toString() = "EditMessageRequest(****)"
}

data class MessageResponse(
    @field:Schema(requiredMode = REQUIRED, description = "방 안에서의 순서") val seq: Long,
    @field:Schema(requiredMode = REQUIRED) val senderId: UUID,
    @field:Schema(requiredMode = REQUIRED) val senderNickname: String,
    @field:Schema(requiredMode = REQUIRED) val text: String,
    @field:Schema(requiredMode = REQUIRED, description = "내가 차단한 사람의 메시지. 내용은 비어 있다") val blocked: Boolean,
    @field:Schema(requiredMode = REQUIRED, description = "보낸 사람이 지운 메시지. 내용은 비어 있다") val deleted: Boolean,
    @field:Schema(requiredMode = REQUIRED, description = "보낸 뒤에 고친 메시지") val edited: Boolean,
    @field:Schema(requiredMode = REQUIRED, description = "사진을 보낸 메시지. 사진은 따로 받는다") val photo: Boolean,
    @field:Schema(requiredMode = REQUIRED) val sentAt: Instant,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "답장이면 원래 메시지. 들어오기 전의 메시지에 한 답장이면 없다")
    val replyTo: MessagePreviewResponse?,
    @field:Schema(requiredMode = REQUIRED, description = "내가 차단한 사람의 것은 빠진다") val reactions: List<ReactionResponse>,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "보낸 화면이 만든 id. 응답을 받지 못한 화면이 보내졌는지 알아본다")
    val requestId: UUID?,
) {
    override fun toString() = "MessageResponse(seq=$seq)"

    companion object {
        fun from(result: MessageResult) = with(result.message) {
            MessageResponse(
                seq,
                senderId,
                result.senderNickname,
                result.shownText,
                result.blocked,
                deleted,
                edited && !result.blocked,
                photoId != null && !result.blocked,
                sentAt,
                result.replyTo?.takeUnless { result.blocked }?.let(MessagePreviewResponse::from),
                if (result.hidden) emptyList() else result.reactions.map(ReactionResponse::from),
                requestId,
            )
        }
    }
}

data class ReactionResponse(
    @field:Schema(requiredMode = REQUIRED) val reaction: Reaction,
    @field:Schema(requiredMode = REQUIRED, description = "이 반응을 한 사람들") val nicknames: List<String>,
    @field:Schema(requiredMode = REQUIRED, description = "나도 했는지") val mine: Boolean,
) {
    companion object {
        fun from(result: ReactionResult) = with(result) { ReactionResponse(reaction, nicknames, mine) }
    }
}

data class ReactRequest(
    @field:NotNull
    val reaction: Reaction?,
)

/** 답장의 원래 메시지와 방 목록에서 짧게 보여 주는 메시지. */
data class MessagePreviewResponse(
    @field:Schema(requiredMode = REQUIRED) val seq: Long,
    @field:Schema(requiredMode = REQUIRED) val senderNickname: String,
    @field:Schema(requiredMode = REQUIRED) val text: String,
    @field:Schema(requiredMode = REQUIRED, description = "내가 차단한 사람의 메시지. 내용은 비어 있다") val blocked: Boolean,
    @field:Schema(requiredMode = REQUIRED, description = "보낸 사람이 지운 메시지. 내용은 비어 있다") val deleted: Boolean,
) {
    override fun toString() = "MessagePreviewResponse(seq=$seq)"

    companion object {
        fun from(result: MessageResult) = MessagePreviewResponse(result.message.seq, result.senderNickname, result.shownText, result.blocked, result.message.deleted)
    }
}

private val MessageResult.shownText get() = if (blocked) "" else message.text

data class MessageListResponse(
    @field:Schema(requiredMode = REQUIRED, description = "오래된 것부터") val messages: List<MessageResponse>,
    @field:Schema(types = ["integer", "null"], format = "int64", description = "같은 방향으로 더 있으면 다음에 넘길 값") val nextCursor: Long?,
    @field:Schema(requiredMode = REQUIRED, description = "이 답에 반영된, 방에서 지운 메시지의 수. 방의 현재 상태에 온 수가 더 크면 다시 읽는다") val deletedMessageCount: Long,
    @field:Schema(requiredMode = REQUIRED, description = "이 답에 반영된, 방에서 메시지의 반응이나 글이 바뀐 횟수. deletedMessageCount 처럼 쓴다") val reactionChangeCount: Long,
) {
    companion object {
        fun from(result: MessageListResult) = MessageListResponse(result.messages.map(MessageResponse::from), result.nextCursor, result.deletedMessageCount, result.reactionChangeCount)
    }
}

data class SearchMessagesRequest(
    @field:NotBlank @field:Size(max = SearchMessagesQuery.TEXT_MAX_LENGTH)
    val text: String?,
    @field:Positive
    @field:Schema(types = ["integer", "null"], format = "int64", description = "이어서 찾을 때 앞 답의 nextCursor")
    val before: Long? = null,
) {
    fun toQuery(roomId: UUID, memberId: UUID) = SearchMessagesQuery(roomId, memberId, text!!, before)

    override fun toString() = "SearchMessagesRequest(****)"
}

data class MarkReadRequest(
    @field:NotNull @field:PositiveOrZero
    val seq: Long?,
)
