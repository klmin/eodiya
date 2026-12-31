package com.klmin.eodiya.chat.adapter.`in`.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.klmin.eodiya.chat.application.port.`in`.ChatListResult
import com.klmin.eodiya.chat.application.port.`in`.ChatSummaryResult
import com.klmin.eodiya.chat.application.port.`in`.ListChatsUseCase
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.room.application.port.`in`.ListMyRoomsQuery
import com.klmin.eodiya.room.domain.RoomCursor
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@RestController
class RoomListController(private val listChatsUseCase: ListChatsUseCase) {

    @GetMapping("/api/rooms")
    fun list(
        @CurrentMemberId memberId: UUID,
        @RequestParam cursor: String?,
        @RequestParam(defaultValue = "20") @Min(1) @Max(ListMyRoomsQuery.MAX_SIZE.toLong()) size: Int,
    ): RoomListResponse = RoomListResponse.from(listChatsUseCase.listChats(ListMyRoomsQuery(memberId, cursor?.let(RoomCursor::parse), size)))
}

data class RoomSummaryResponse(
    @field:Schema(requiredMode = REQUIRED) val id: UUID,
    @field:Schema(requiredMode = REQUIRED) val name: String,
    @field:Schema(requiredMode = REQUIRED) val participantCount: Int,
    @field:Schema(requiredMode = REQUIRED) val unreadCount: Long,
    @field:Schema(requiredMode = REQUIRED, description = "마지막 메시지를 보낸 때. 없으면 방을 만든 때") val lastActiveAt: Instant,
    @field:Schema(requiredMode = REQUIRED, description = "내가 이 방의 알림을 껐는지") val muted: Boolean,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    @field:Schema(description = "마지막 메시지. 들어온 뒤에 온 것이 없으면 없다")
    val lastMessage: MessagePreviewResponse?,
) {
    companion object {
        fun from(result: ChatSummaryResult) = with(result.summary) {
            RoomSummaryResponse(room.id, room.name, room.participants.size, unreadCount, room.lastActiveAt, muted, result.lastMessage?.let(MessagePreviewResponse::from))
        }
    }
}

data class RoomListResponse(
    @field:Schema(requiredMode = REQUIRED) val rooms: List<RoomSummaryResponse>,
    @field:Schema(types = ["string", "null"]) val nextCursor: String?,
) {
    companion object {
        fun from(result: ChatListResult) = RoomListResponse(result.chats.map(RoomSummaryResponse::from), result.nextCursor?.toString())
    }
}
