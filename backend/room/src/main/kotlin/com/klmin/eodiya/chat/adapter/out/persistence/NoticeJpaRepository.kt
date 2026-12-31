package com.klmin.eodiya.chat.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

internal interface NoticeJpaRepository : JpaRepository<NoticeJpaEntity, UUID> {
    fun deleteByRoomIdAndSeq(roomId: UUID, seq: Long): Long
}
