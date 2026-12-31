package com.klmin.eodiya.chat.adapter.out.persistence

import com.klmin.eodiya.chat.application.port.out.NoticePort
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class NoticePersistenceAdapter(private val repository: NoticeJpaRepository) : NoticePort {

    override fun find(roomId: UUID): Long? = repository.findByIdOrNull(roomId)?.seq

    // 이미 있으면 바꾼다. 방 행을 잠근 뒤에 불러 겹치지 않는다
    override fun save(roomId: UUID, seq: Long) {
        repository.save(NoticeJpaEntity(roomId, seq))
    }

    override fun delete(roomId: UUID, seq: Long): Boolean = repository.deleteByRoomIdAndSeq(roomId, seq) > 0
}
