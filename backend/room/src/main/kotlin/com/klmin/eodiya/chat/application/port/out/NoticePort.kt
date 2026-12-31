package com.klmin.eodiya.chat.application.port.out

import java.util.UUID

interface NoticePort {
    /** 걸어 둔 메시지의 번호. */
    fun find(roomId: UUID): Long?

    fun save(roomId: UUID, seq: Long)

    /** 이 메시지가 걸려 있으면 내린다. 아니면 false. */
    fun delete(roomId: UUID, seq: Long): Boolean
}
