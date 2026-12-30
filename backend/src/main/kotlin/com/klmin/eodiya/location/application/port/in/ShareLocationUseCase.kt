package com.klmin.eodiya.location.application.port.`in`

import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.Sharing
import java.util.UUID

interface ShareLocationUseCase {
    fun start(command: StartSharingCommand): Sharing

    /** 끄면 위치가 바로 안 보인다. 켜져 있지 않았어도 된다. */
    fun stop(roomId: UUID, memberId: UUID)

    fun getActiveSharings(memberId: UUID): List<Sharing>

    /** 기기는 위치를 한 번만 보내고, 지금 공유를 켠 방에만 전해진다. 켠 방이 없으면 저장하지 않고 409. */
    fun updateLocation(memberId: UUID, coordinate: Coordinate)
}
