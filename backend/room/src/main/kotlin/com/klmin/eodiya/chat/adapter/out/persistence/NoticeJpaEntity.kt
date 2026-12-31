package com.klmin.eodiya.chat.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "room_notices")
internal class NoticeJpaEntity(roomId: UUID, seq: Long) {

    @Id
    @Column(name = "room_id")
    var roomId: UUID = roomId
        protected set

    @Column(nullable = false)
    var seq: Long = seq
        protected set
}
