package com.klmin.eodiya.chat.adapter.`in`.web

import com.klmin.eodiya.chat.application.port.`in`.ListSentMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.ListSentMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SentMessageListResult
import com.klmin.eodiya.chat.domain.ChatMessage
import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@RestController
class SentMessagesController(private val listSentMessagesUseCase: ListSentMessagesUseCase) {

    /** 내 정보를 내려받을 때 쓴다. 나간 방에 남은 것도 나오고, 오래된 것부터다. */
    @RateLimited("list-sent-messages", limit = 300, periodSeconds = 60)
    @GetMapping("/api/me/messages")
    fun listSent(@CurrentMemberId memberId: UUID, @RequestParam cursor: UUID?): SentMessageListResponse = SentMessageListResponse.from(listSentMessagesUseCase.listSent(ListSentMessagesQuery(memberId, cursor)))
}

data class SentMessageListResponse(
    @field:Schema(requiredMode = REQUIRED) val messages: List<SentMessageResponse>,
    @field:Schema(types = ["string", "null"], format = "uuid") val nextCursor: UUID?,
) {
    companion object {
        fun from(result: SentMessageListResult) = SentMessageListResponse(result.messages.map(SentMessageResponse::from), result.nextCursor)
    }
}

data class SentMessageResponse(
    @field:Schema(requiredMode = REQUIRED) val roomId: UUID,
    @field:Schema(requiredMode = REQUIRED) val text: String,
    @field:Schema(requiredMode = REQUIRED, description = "사진을 보낸 메시지") val photo: Boolean,
    @field:Schema(requiredMode = REQUIRED) val sentAt: Instant,
) {
    override fun toString() = "SentMessageResponse(roomId=$roomId)"

    companion object {
        fun from(message: ChatMessage) = with(message) { SentMessageResponse(roomId, text, photoId != null, sentAt) }
    }
}
