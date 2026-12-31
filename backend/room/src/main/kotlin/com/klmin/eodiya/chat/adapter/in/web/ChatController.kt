package com.klmin.eodiya.chat.adapter.`in`.web

import com.klmin.eodiya.chat.application.port.`in`.DeleteMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.EditMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.EditMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.ReactUseCase
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/rooms/{roomId}/messages")
class ChatController(
    private val sendMessageUseCase: SendMessageUseCase,
    private val readMessagesUseCase: ReadMessagesUseCase,
    private val deleteMessageUseCase: DeleteMessageUseCase,
    private val editMessageUseCase: EditMessageUseCase,
    private val reactUseCase: ReactUseCase,
) {

    @RateLimited("send-message", limit = 60, periodSeconds = 60)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun sendMessage(
        @CurrentMemberId memberId: UUID,
        @PathVariable roomId: UUID,
        @Valid @RequestBody request: SendMessageRequest,
    ): MessageResponse = MessageResponse.from(sendMessageUseCase.send(request.toCommand(roomId, memberId)))

    /** 둘 다 없으면 가장 최근 것부터. before 는 지난 대화, after 는 새 메시지를 이어 읽을 때 쓴다. */
    @GetMapping
    fun listMessages(
        @CurrentMemberId memberId: UUID,
        @PathVariable roomId: UUID,
        @RequestParam before: Long?,
        @RequestParam after: Long?,
        @RequestParam(defaultValue = "50") @Min(1) @Max(ListMessagesQuery.MAX_SIZE.toLong()) size: Int,
    ): MessageListResponse {
        if (before != null && after != null) throw DomainValidationException("before 와 after 는 함께 쓸 수 없습니다.")
        val cursor = after?.let(MessageCursor::After) ?: MessageCursor.Before(before)
        return MessageListResponse.from(readMessagesUseCase.list(ListMessagesQuery(roomId, memberId, cursor, size)))
    }

    /** 최근 것부터 찾는다. 찾는 말이 주소에 실려 접속 기록에 남지 않게 본문으로 받는다. */
    @RateLimited("search-messages", limit = 60, periodSeconds = 60)
    @PostMapping("/search")
    fun searchMessages(
        @CurrentMemberId memberId: UUID,
        @PathVariable roomId: UUID,
        @Valid @RequestBody request: SearchMessagesRequest,
    ): MessageListResponse = MessageListResponse.from(readMessagesUseCase.search(request.toQuery(roomId, memberId)))

    /** 내가 보낸 것만. 내용은 모두에게서 지워지고 자리는 남는다. */
    @RateLimited("delete-message", limit = 60, periodSeconds = 60)
    @DeleteMapping("/{seq}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteMessage(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable seq: Long) {
        deleteMessageUseCase.delete(roomId, seq, memberId)
    }

    /** 내가 보낸 글만, 보낸 지 15분 안에. 지났으면 409 다. 알림은 다시 가지 않는다. */
    @RateLimited("edit-message", limit = 60, periodSeconds = 60)
    @PutMapping("/{seq}")
    fun editMessage(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable seq: Long, @Valid @RequestBody request: EditMessageRequest): MessageResponse = MessageResponse.from(editMessageUseCase.edit(EditMessageCommand(roomId, seq, memberId, request.text!!)))

    /** 메시지마다 하나다. 다른 것을 하면 바뀐다. 알림은 가지 않는다. */
    @RateLimited("react", limit = 60, periodSeconds = 60)
    @PutMapping("/{seq}/reaction")
    fun react(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable seq: Long, @Valid @RequestBody request: ReactRequest): MessageResponse = MessageResponse.from(reactUseCase.react(roomId, seq, memberId, request.reaction!!))

    @RateLimited("react", limit = 60, periodSeconds = 60)
    @DeleteMapping("/{seq}/reaction")
    fun removeReaction(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable seq: Long): MessageResponse = MessageResponse.from(reactUseCase.react(roomId, seq, memberId, null))

    /** 안 읽은 수를 세는 기준. 앞 번호를 보내도 되돌아가지 않는다. */
    @PutMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun markRead(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @Valid @RequestBody request: MarkReadRequest) {
        readMessagesUseCase.markRead(roomId, memberId, request.seq!!)
    }
}
