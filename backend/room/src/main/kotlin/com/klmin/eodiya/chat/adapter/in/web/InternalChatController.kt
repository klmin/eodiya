package com.klmin.eodiya.chat.adapter.`in`.web

import com.klmin.eodiya.chat.application.port.`in`.RemoveMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import io.swagger.v3.oas.annotations.Hidden
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@Hidden
@RestController
class InternalChatController(private val sendMessageUseCase: SendMessageUseCase, private val removeMessageUseCase: RemoveMessageUseCase) {

    /** location 이 도착을 알릴 때 부른다. 참여자가 아니면 보통의 메시지처럼 거절된다. */
    @PostMapping("/internal/rooms/{roomId}/messages")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun send(@PathVariable roomId: UUID, @Valid @RequestBody request: SendOnBehalfRequest) {
        sendMessageUseCase.send(SendMessageCommand(roomId, request.senderId!!, request.text!!))
    }

    /** 운영자가 서버에서 infra/prod/operator.sh 로 부른다 (ADR 0036). */
    @DeleteMapping("/internal/rooms/{roomId}/messages/{seq}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun remove(@PathVariable roomId: UUID, @PathVariable seq: Long) = removeMessageUseCase.remove(roomId, seq)
}

data class SendOnBehalfRequest(@field:NotNull val senderId: UUID?, @field:NotNull val text: String?) {
    override fun toString() = "SendOnBehalfRequest(senderId=$senderId)"
}
