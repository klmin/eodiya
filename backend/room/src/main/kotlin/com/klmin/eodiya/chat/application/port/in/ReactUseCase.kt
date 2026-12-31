package com.klmin.eodiya.chat.application.port.`in`

import com.klmin.eodiya.chat.domain.Reaction
import java.util.UUID

interface ReactUseCase {
    /** 메시지마다 하나다. 다른 것을 하면 바뀌고 null 이면 거둔다. 바뀐 메시지를 돌려준다. 내용을 볼 수 없는 메시지면 MessageNotFoundException. */
    fun react(roomId: UUID, seq: Long, memberId: UUID, reaction: Reaction?): MessageResult
}
