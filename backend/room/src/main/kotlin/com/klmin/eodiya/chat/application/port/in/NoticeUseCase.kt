package com.klmin.eodiya.chat.application.port.`in`

import java.util.UUID

/** 방 위에 걸어 두는 메시지 하나. 참여자면 누구나 걸고 내린다. */
interface NoticeUseCase {
    /** 걸어 둔 메시지. 대화에서 내용을 볼 수 없는 것(들어오기 전, 지운 것, 차단한 사람의 것)이면 없는 것으로 답한다. */
    fun getNotice(roomId: UUID, memberId: UUID): MessageResult?

    /** 이미 다른 것이 걸려 있으면 바꾼다. 내용을 볼 수 없는 메시지면 MessageNotFoundException. */
    fun pin(roomId: UUID, seq: Long, memberId: UUID)

    /** seq 가 걸려 있을 때만 내린다. 그사이 다른 것으로 바뀌었으면 그대로 둔다. */
    fun unpin(roomId: UUID, seq: Long, memberId: UUID)
}
