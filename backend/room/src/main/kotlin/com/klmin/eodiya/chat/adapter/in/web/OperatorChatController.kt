package com.klmin.eodiya.chat.adapter.`in`.web

import com.klmin.eodiya.chat.application.port.`in`.CountChatUseCase
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate

/** 운영자만 부를 수 있다. 권한은 IdentitySecurityConfig 가 확인한다. 수만 준다 (ADR 0048). */
@RestController
class OperatorChatController(private val countChatUseCase: CountChatUseCase) {

    @GetMapping("/api/operator/chat-stats")
    fun count(): ChatStatsResponse = ChatStatsResponse(countChatUseCase.countDaily().map { DailyChatResponse(it.date, it.messages, it.senders, it.rooms) })
}

data class ChatStatsResponse(@field:Schema(requiredMode = REQUIRED, description = "최근 날부터") val days: List<DailyChatResponse>)

data class DailyChatResponse(
    @field:Schema(requiredMode = REQUIRED) val date: LocalDate,
    @field:Schema(requiredMode = REQUIRED) val messages: Int,
    @field:Schema(requiredMode = REQUIRED, description = "메시지를 보낸 사람의 수") val senders: Int,
    @field:Schema(requiredMode = REQUIRED, description = "메시지가 오간 방의 수") val rooms: Int,
)
