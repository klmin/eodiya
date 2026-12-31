package com.klmin.eodiya.location.application.service

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.location.application.LiveRoomNotFoundException
import com.klmin.eodiya.location.application.port.`in`.HandleRoomChangeUseCase
import com.klmin.eodiya.location.application.port.`in`.ShareLocationUseCase
import com.klmin.eodiya.location.application.port.`in`.StartSharingCommand
import com.klmin.eodiya.location.application.port.`in`.ViewLiveRoomUseCase
import com.klmin.eodiya.location.application.port.out.LiveLocationPort
import com.klmin.eodiya.location.application.port.out.NotifyLiveRoomPort
import com.klmin.eodiya.location.application.port.out.RoomPort
import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.Destination
import com.klmin.eodiya.location.domain.LiveRoom
import com.klmin.eodiya.location.domain.LiveView
import com.klmin.eodiya.location.domain.Participant
import com.klmin.eodiya.location.domain.Sharing
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.DateTimeException
import java.time.ZoneId
import java.util.UUID

// 위치는 Redis 에만 있어서 DB 트랜잭션이 없다
@Service
class LiveLocationService(
    private val roomPort: RoomPort,
    private val liveLocationPort: LiveLocationPort,
    private val notifyLiveRoomPort: NotifyLiveRoomPort,
    private val clock: Clock,
) : ShareLocationUseCase,
    ViewLiveRoomUseCase,
    HandleRoomChangeUseCase {

    override fun start(command: StartSharingCommand): Sharing {
        val joinedAt = joinedAt(command.roomId, command.memberId) ?: throw LiveRoomNotFoundException()
        val now = clock.instant()
        val expiresAt = command.period.expiresAt(now, zoneOf(command.timeZone))
        val sharing = Sharing(command.roomId, command.memberId, joinedAt, expiresAt)
        liveLocationPort.startSharing(sharing, now)
        // 켜는 사이에 방을 나갔다면 나감 이벤트의 정리가 이미 지나갔을 수 있어 여기서 되돌린다. 묻지 못했을 때도 켜진 채로 두지 않는다
        var stillHere = false
        try {
            stillHere = joinedAt(command.roomId, command.memberId) == joinedAt
        } finally {
            // 그사이 다시 들어와 새로 켠 것은 두고, 이번 참여의 것만 끈다
            if (!stillHere) left(command.roomId, listOf(Participant(command.memberId, joinedAt)))
        }
        if (!stillHere) throw LiveRoomNotFoundException()
        notifyLiveRoomPort.changed(command.roomId)
        return sharing
    }

    override fun stop(roomId: UUID, memberId: UUID) {
        liveLocationPort.stopSharing(roomId, memberId, clock.instant())
        notifyLiveRoomPort.changed(roomId)
    }

    override fun setDestination(roomId: UUID, memberId: UUID, destination: Destination) {
        if (!liveLocationPort.saveDestination(roomId, memberId, destination, clock.instant())) throw ConflictException("위치 공유가 꺼져 있습니다.")
    }

    override fun clearDestination(roomId: UUID, memberId: UUID) = liveLocationPort.deleteDestination(roomId, memberId)

    override fun getActiveSharings(memberId: UUID): List<Sharing> = liveLocationPort.findActiveSharings(memberId, clock.instant())

    override fun updateLocation(memberId: UUID, deviceId: String, coordinate: Coordinate) {
        forgetEndedParticipations(memberId)
        val rooms = liveLocationPort.saveIfSharing(memberId, coordinate, clock.instant())
        if (rooms.isEmpty()) throw ConflictException("위치 공유가 꺼져 있습니다.")
        rooms.keys.forEach(notifyLiveRoomPort::changed)
        rooms.forEach { (roomId, destination) -> if (destination?.isReachedBy(coordinate, deviceId) == true) arrive(roomId, memberId, destination) }
    }

    // 나감 이벤트가 늦거나 빠져도, 나간 방 때문에 위치를 저장하거나 예전 목적지에 도착했다고 말하지 않는다
    private fun forgetEndedParticipations(memberId: UUID) = getActiveSharings(memberId).forEach { sharing ->
        val joinedAt = try {
            joinedAt(sharing.roomId, memberId)
        } catch (_: UnavailableException) {
            // 모르면 끄지 않는다. 보여 줄 때도 묻지 못하므로 그동안 위치가 나가지는 않는다
            return@forEach
        }
        if (joinedAt != sharing.joinedAt) liveLocationPort.endParticipation(sharing.roomId, Participant(memberId, sharing.joinedAt), clock.instant())
    }

    // 먼저 끈 한 번만 알린다. 알리는 데 실패하더라도 도착한 뒤에 계속 공유되는 것보다 낫다
    private fun arrive(roomId: UUID, memberId: UUID, destination: Destination) {
        if (!liveLocationPort.stopSharingAt(destination, roomId, memberId, clock.instant())) return
        notifyLiveRoomPort.changed(roomId)
        try {
            roomPort.say(roomId, memberId, ARRIVED)
        } catch (e: RuntimeException) {
            // 같이 도착한 다른 방은 이어서 처리한다
            log.warn("arrival message failed: room={} {}", roomId, e.javaClass.simpleName)
        }
    }

    override fun view(roomId: UUID, viewerId: UUID): LiveView = snapshot(roomId).viewedBy(viewerId) ?: throw LiveRoomNotFoundException()

    // 참여자 목록은 매번 방의 주인에게 묻는다. 공유 상태가 남아 있어도 방을 나간 사람은 여기서 빠진다
    override fun snapshot(roomId: UUID): LiveRoom {
        val (participants, blocks, latestMessageSeq, deletedMessageCount) = roomPort.getPresence(roomId)
        return LiveRoom(liveLocationPort.findParticipants(roomId, participants), blocks, latestMessageSeq, deletedMessageCount, clock.instant())
    }

    override fun changed(roomId: UUID) = notifyLiveRoomPort.changed(roomId)

    override fun left(roomId: UUID, participants: List<Participant>) {
        participants.forEach { liveLocationPort.endParticipation(roomId, it, clock.instant()) }
        notifyLiveRoomPort.changed(roomId)
    }

    private fun joinedAt(roomId: UUID, memberId: UUID) = roomPort.getPresence(roomId).participants.find { it.memberId == memberId }?.joinedAt

    private fun zoneOf(id: String): ZoneId = try {
        ZoneId.of(id)
    } catch (_: DateTimeException) {
        throw DomainValidationException("시간대가 올바르지 않습니다.")
    }

    private companion object {
        private val log = LoggerFactory.getLogger(LiveLocationService::class.java)
        const val ARRIVED = "📍 목적지에 도착했어요. 위치 공유를 껐어요."
    }
}
