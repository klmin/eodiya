package com.klmin.eodiya.location.application.port.out

import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.Destination
import com.klmin.eodiya.location.domain.LiveParticipant
import com.klmin.eodiya.location.domain.Participant
import com.klmin.eodiya.location.domain.Sharing
import java.time.Instant
import java.util.UUID

interface LiveLocationPort {
    fun startSharing(sharing: Sharing, now: Instant)

    /** 켠 방이 하나도 남지 않으면 위치도 같이 지우고, 남아 있으면 그 공유들이 끝나는 때까지만 위치를 둔다. */
    fun stopSharing(roomId: UUID, memberId: UUID, now: Instant)

    /** 이 참여에서 켠 공유일 때만 끈다. 다시 들어와 새로 켠 것은 그대로 둔다. */
    fun endParticipation(roomId: UUID, participant: Participant, now: Instant)

    /** 공유가 켜져 있지 않으면 저장하지 않고 false. */
    fun saveDestination(roomId: UUID, memberId: UUID, destination: Destination, now: Instant): Boolean

    fun deleteDestination(roomId: UUID, memberId: UUID)

    /** 목적지가 그대로일 때만 그 방의 공유를 끄고 true. 위치가 겹쳐 들어와도 한 번만 true 다. */
    fun stopSharingAt(destination: Destination, roomId: UUID, memberId: UUID, now: Instant): Boolean

    fun findActiveSharings(memberId: UUID, now: Instant): List<Sharing>

    /**
     * 공유를 켠 방이 있을 때만 위치를 저장하고 그 방들과 방마다 정한 목적지를 돌려준다.
     * 확인과 저장이 하나로 묶여 있어 끄기와 겹쳐도 끈 뒤에 위치가 남지 않는다.
     */
    fun saveIfSharing(memberId: UUID, coordinate: Coordinate, now: Instant): Map<UUID, Destination?>

    /** 모두의 공유 상태와 위치를 한 시점에서 읽는다. 나눠 읽으면 동시에 켠 적 없는 두 사람이 서로 켠 것처럼 보일 수 있다. */
    fun findParticipants(roomId: UUID, participants: List<Participant>): List<LiveParticipant>
}
