package com.klmin.eodiya.location.application.port.out

import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.LiveParticipant
import com.klmin.eodiya.location.domain.Sharing
import java.time.Instant
import java.util.UUID

interface LiveLocationPort {
    fun startSharing(sharing: Sharing)

    /** 켠 방이 하나도 남지 않으면 위치도 같이 지운다. */
    fun stopSharing(roomId: UUID, memberId: UUID, now: Instant)

    fun findActiveSharings(memberId: UUID, now: Instant): List<Sharing>

    /**
     * 공유를 켠 방이 있을 때만 위치를 저장하고 그 방들을 돌려준다.
     * 확인과 저장이 하나로 묶여 있어 끄기와 겹쳐도 끈 뒤에 위치가 남지 않는다.
     */
    fun saveIfSharing(memberId: UUID, coordinate: Coordinate, now: Instant): List<UUID>

    fun findParticipants(roomId: UUID, memberIds: List<UUID>): List<LiveParticipant>
}
