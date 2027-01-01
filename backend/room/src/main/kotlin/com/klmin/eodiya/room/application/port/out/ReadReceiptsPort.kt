package com.klmin.eodiya.room.application.port.out

import java.util.UUID

interface ReadReceiptsPort {
    /** 이 가운데 읽음 표시를 끈 사람. */
    fun findOffAmong(memberIds: Collection<UUID>): Set<UUID>

    /** 이미 껐으면 false. */
    fun turnOff(memberId: UUID): Boolean

    /** 이미 켜져 있으면 false. */
    fun turnOn(memberId: UUID): Boolean
}
