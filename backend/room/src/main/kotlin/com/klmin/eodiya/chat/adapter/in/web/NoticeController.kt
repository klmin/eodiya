package com.klmin.eodiya.chat.adapter.`in`.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.klmin.eodiya.chat.application.port.`in`.NoticeUseCase
import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/rooms/{roomId}")
class NoticeController(private val noticeUseCase: NoticeUseCase) {

    @GetMapping("/notice")
    fun getNotice(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID): RoomNoticeResponse = RoomNoticeResponse(noticeUseCase.getNotice(roomId, memberId)?.let(MessageResponse::from))

    // 방에 메시지와 알림이 가므로 자주 바꾸지 못하게 한다
    @RateLimited("change-notice", limit = 20, periodSeconds = 600)
    @PutMapping("/messages/{seq}/notice")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun pinNotice(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable seq: Long) {
        noticeUseCase.pin(roomId, seq, memberId)
    }

    /** 그사이 다른 메시지로 바뀌었으면 그대로 둔다. */
    @RateLimited("change-notice", limit = 20, periodSeconds = 600)
    @DeleteMapping("/messages/{seq}/notice")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unpinNotice(@CurrentMemberId memberId: UUID, @PathVariable roomId: UUID, @PathVariable seq: Long) {
        noticeUseCase.unpin(roomId, seq, memberId)
    }
}

data class RoomNoticeResponse(
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "걸어 둔 메시지. 없거나 나에게 보이지 않는 메시지면 없다")
    val notice: MessageResponse?,
)
