package com.klmin.eodiya.location.application.port.`in`

import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.Destination
import com.klmin.eodiya.location.domain.Sharing
import java.util.UUID

interface ShareLocationUseCase {
    fun start(command: StartSharingCommand): Sharing

    /** 끄면 위치가 바로 안 보인다. 켜져 있지 않았어도 된다. */
    fun stop(roomId: UUID, memberId: UUID)

    /** 공유를 켠 방에서만 정할 수 있다. 정한 기기가 도착하면 방에 알리고 그 방의 공유를 끈다. 공유가 꺼지면 목적지도 없어진다. */
    fun setDestination(roomId: UUID, memberId: UUID, destination: Destination)

    fun clearDestination(roomId: UUID, memberId: UUID)

    fun getActiveSharings(memberId: UUID): List<Sharing>

    /** 기기는 위치를 한 번만 보내고, 지금 공유를 켠 방에만 전해진다. 켠 방이 없으면 저장하지 않고 409. */
    fun updateLocation(memberId: UUID, deviceId: String, coordinate: Coordinate)
}
