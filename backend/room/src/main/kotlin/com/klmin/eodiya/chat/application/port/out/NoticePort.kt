package com.klmin.eodiya.chat.application.port.out

import java.util.UUID

interface NoticePort {
    /** 걸어 둔 메시지의 번호. */
    fun find(roomId: UUID): Long?

    /** 걸려 있던 것이 있으면 바꾼다. 방 행을 잠근 뒤에 부른다. */
    fun save(roomId: UUID, seq: Long)

    /** 이 메시지가 걸려 있으면 내린다. 아니면 false. */
    fun delete(roomId: UUID, seq: Long): Boolean
}
