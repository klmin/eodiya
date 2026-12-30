package com.klmin.eodiya.location.application.service

import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.location.application.LiveRoomNotFoundException
import com.klmin.eodiya.location.application.port.`in`.HandleRoomChangeUseCase
import com.klmin.eodiya.location.application.port.`in`.ShareLocationUseCase
import com.klmin.eodiya.location.application.port.`in`.StartSharingCommand
import com.klmin.eodiya.location.application.port.`in`.ViewLiveRoomUseCase
import com.klmin.eodiya.location.application.port.out.LiveLocationPort
import com.klmin.eodiya.location.application.port.out.NotifyLiveRoomPort
import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.LiveRoom
import com.klmin.eodiya.location.domain.LiveView
import com.klmin.eodiya.location.domain.Sharing
import com.klmin.eodiya.room.application.port.`in`.GetParticipantsUseCase
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.DateTimeException
import java.time.ZoneId
import java.util.UUID

// 위치는 Redis 에만 있어서 DB 트랜잭션이 없다
@Service
class LiveLocationService(
    private val getParticipantsUseCase: GetParticipantsUseCase,
    private val readMessagesUseCase: ReadMessagesUseCase,
    private val liveLocationPort: LiveLocationPort,
    private val notifyLiveRoomPort: NotifyLiveRoomPort,
    private val clock: Clock,
) : ShareLocationUseCase,
    ViewLiveRoomUseCase,
    HandleRoomChangeUseCase {

    override fun start(command: StartSharingCommand): Sharing {
        if (!isParticipant(command.roomId, command.memberId)) throw LiveRoomNotFoundException()
        val now = clock.instant()
        val expiresAt = command.period.expiresAt(now, zoneOf(command.timeZone))
        val sharing = Sharing(command.roomId, command.memberId, expiresAt)
        liveLocationPort.startSharing(sharing, now)
        // 켜는 사이에 방을 나갔다면 나가기의 정리가 이미 지나갔을 수 있어 여기서 되돌린다
        if (!isParticipant(command.roomId, command.memberId)) {
            liveLocationPort.stopSharing(command.roomId, command.memberId, clock.instant())
            throw LiveRoomNotFoundException()
        }
        notifyLiveRoomPort.changed(command.roomId)
        return sharing
    }

    override fun stop(roomId: UUID, memberId: UUID) {
        liveLocationPort.stopSharing(roomId, memberId, clock.instant())
        notifyLiveRoomPort.changed(roomId)
    }

    override fun getActiveSharings(memberId: UUID): List<Sharing> = liveLocationPort.findActiveSharings(memberId, clock.instant())

    override fun updateLocation(memberId: UUID, coordinate: Coordinate) {
        val rooms = liveLocationPort.saveIfSharing(memberId, coordinate, clock.instant())
        if (rooms.isEmpty()) throw ConflictException("위치 공유가 꺼져 있습니다.")
        rooms.forEach(notifyLiveRoomPort::changed)
    }

    override fun view(roomId: UUID, viewerId: UUID): LiveView = snapshot(roomId).viewedBy(viewerId) ?: throw LiveRoomNotFoundException()

    // 참여자 목록은 매번 DB 에서 읽는다. 공유 상태가 남아 있어도 방을 나간 사람은 여기서 빠진다
    override fun snapshot(roomId: UUID): LiveRoom {
        val memberIds = getParticipantsUseCase.getParticipantIds(roomId)
        return LiveRoom(liveLocationPort.findParticipants(roomId, memberIds), readMessagesUseCase.getLatestSeq(roomId), clock.instant())
    }

    override fun joining(roomId: UUID, memberId: UUID) = liveLocationPort.stopSharing(roomId, memberId, clock.instant())

    override fun changed(roomId: UUID) = notifyLiveRoomPort.changed(roomId)

    override fun left(roomId: UUID, memberIds: List<UUID>) {
        memberIds.forEach { liveLocationPort.stopSharing(roomId, it, clock.instant()) }
        notifyLiveRoomPort.changed(roomId)
    }

    private fun isParticipant(roomId: UUID, memberId: UUID) = memberId in getParticipantsUseCase.getParticipantIds(roomId)

    private fun zoneOf(id: String): ZoneId = try {
        ZoneId.of(id)
    } catch (_: DateTimeException) {
        throw DomainValidationException("시간대가 올바르지 않습니다.")
    }
}
