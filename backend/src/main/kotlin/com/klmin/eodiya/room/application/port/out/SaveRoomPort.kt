package com.klmin.eodiya.room.application.port.out

import com.klmin.eodiya.room.domain.Room

interface SaveRoomPort {
    fun save(room: Room)

    /** findBy...ForUpdate 로 읽은 방의 바뀐 값을 반영한다. */
    fun update(room: Room)

    fun delete(room: Room)
}
