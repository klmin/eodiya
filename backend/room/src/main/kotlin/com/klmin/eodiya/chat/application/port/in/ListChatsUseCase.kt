package com.klmin.eodiya.chat.application.port.`in`

import com.klmin.eodiya.room.application.port.`in`.ListMyRoomsQuery
import com.klmin.eodiya.room.application.port.`in`.RoomSummaryResult
import com.klmin.eodiya.room.domain.RoomCursor

interface ListChatsUseCase {
    /** 내가 참여한 방과 거기서 내가 볼 수 있는 마지막 메시지. 최근에 대화한 순서. */
    fun listChats(query: ListMyRoomsQuery): ChatListResult
}

data class ChatListResult(val chats: List<ChatSummaryResult>, val nextCursor: RoomCursor?)

/** lastMessage 는 대화에서 읽을 때와 같은 규칙으로 가려진다. 들어온 뒤에 온 것이 없으면 null. */
data class ChatSummaryResult(val summary: RoomSummaryResult, val lastMessage: MessageResult?)
