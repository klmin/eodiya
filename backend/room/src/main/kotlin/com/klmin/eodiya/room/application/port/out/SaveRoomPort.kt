package com.klmin.eodiya.room.application.port.out

import com.klmin.eodiya.room.domain.Reminder
import com.klmin.eodiya.room.domain.Room
import java.util.UUID

interface SaveRoomPort {
    fun save(room: Room)

    /** findBy...ForUpdate 로 읽은 방의 바뀐 값을 반영한다. */
    fun update(room: Room)

    fun delete(room: Room)

    /** 읽은 번호를 seq 까지 올린다. 줄어들지 않고, 방의 마지막 번호를 넘지 않는다. 이미 읽었거나 참여자가 아니면 false. */
    fun raiseReadSeq(roomId: UUID, memberId: UUID, seq: Long): Boolean

    /** 참여자가 아니면 false. */
    fun setMuted(roomId: UUID, memberId: UUID, muted: Boolean): Boolean

    /** 참여자가 아니면 false. */
    fun setReminder(roomId: UUID, memberId: UUID, reminder: Reminder): Boolean
}
