package com.klmin.eodiya.location.application.service

import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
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
import com.klmin.eodiya.location.domain.Destination
import com.klmin.eodiya.location.domain.LiveRoom
import com.klmin.eodiya.location.domain.LiveView
import com.klmin.eodiya.location.domain.Sharing
import com.klmin.eodiya.room.application.port.`in`.GetParticipantsUseCase
import org.slf4j.LoggerFactory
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
    private val sendMessageUseCase: SendMessageUseCase,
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

    override fun setDestination(roomId: UUID, memberId: UUID, destination: Destination) {
        if (!liveLocationPort.saveDestination(roomId, memberId, destination, clock.instant())) throw ConflictException("위치 공유가 꺼져 있습니다.")
    }

    override fun clearDestination(roomId: UUID, memberId: UUID) = liveLocationPort.deleteDestination(roomId, memberId)

    override fun getActiveSharings(memberId: UUID): List<Sharing> = liveLocationPort.findActiveSharings(memberId, clock.instant())

    override fun updateLocation(memberId: UUID, deviceId: String, coordinate: Coordinate) {
        val rooms = liveLocationPort.saveIfSharing(memberId, coordinate, clock.instant())
        if (rooms.isEmpty()) throw ConflictException("위치 공유가 꺼져 있습니다.")
        rooms.keys.forEach(notifyLiveRoomPort::changed)
        rooms.forEach { (roomId, destination) -> if (destination?.isReachedBy(coordinate, deviceId) == true) arrive(roomId, memberId, destination) }
    }

    // 먼저 끈 한 번만 알린다. 알리는 데 실패하더라도 도착한 뒤에 계속 공유되는 것보다 낫다
    private fun arrive(roomId: UUID, memberId: UUID, destination: Destination) {
        if (!liveLocationPort.stopSharingAt(destination, roomId, memberId, clock.instant())) return
        notifyLiveRoomPort.changed(roomId)
        try {
            sendMessageUseCase.send(SendMessageCommand(roomId, memberId, ARRIVED))
        } catch (e: RuntimeException) {
            // 같이 도착한 다른 방은 이어서 처리한다
            log.warn("arrival message failed: room={} {}", roomId, e.javaClass.simpleName)
        }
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

    private companion object {
        private val log = LoggerFactory.getLogger(LiveLocationService::class.java)
        const val ARRIVED = "📍 목적지에 도착했어요. 위치 공유를 껐어요."
    }
}
