package com.klmin.eodiya.room.application.service

import com.klmin.eodiya.block.application.port.`in`.GetBlocksUseCase
import com.klmin.eodiya.common.id.newId
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.room.application.RoomNotFoundException
import com.klmin.eodiya.room.application.port.`in`.ChooseReminderUseCase
import com.klmin.eodiya.room.application.port.`in`.GetPresenceUseCase
import com.klmin.eodiya.room.application.port.`in`.GetRoomAudienceUseCase
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.InvitationResult
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ListMyRoomsQuery
import com.klmin.eodiya.room.application.port.`in`.ManageRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.MessageRangeResult
import com.klmin.eodiya.room.application.port.`in`.MessageSequenceUseCase
import com.klmin.eodiya.room.application.port.`in`.MuteRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.NextMessageResult
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.PresenceResult
import com.klmin.eodiya.room.application.port.`in`.ReadResult
import com.klmin.eodiya.room.application.port.`in`.RefreshRoomsUseCase
import com.klmin.eodiya.room.application.port.`in`.RoomAudienceResult
import com.klmin.eodiya.room.application.port.`in`.RoomDetailResult
import com.klmin.eodiya.room.application.port.`in`.RoomListResult
import com.klmin.eodiya.room.application.port.`in`.RoomSummaryResult
import com.klmin.eodiya.room.application.port.out.LoadRoomPort
import com.klmin.eodiya.room.application.port.out.PublishRoomEventPort
import com.klmin.eodiya.room.application.port.out.ReadReceiptsPort
import com.klmin.eodiya.room.application.port.out.SaveRoomPort
import com.klmin.eodiya.room.domain.InviteCode
import com.klmin.eodiya.room.domain.Reminder
import com.klmin.eodiya.room.domain.Room
import com.klmin.eodiya.room.domain.RoomClosed
import com.klmin.eodiya.room.domain.RoomCursor
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
@Transactional(readOnly = true)
class RoomService(
    private val loadRoomPort: LoadRoomPort,
    private val saveRoomPort: SaveRoomPort,
    private val readReceiptsPort: ReadReceiptsPort,
    private val getMembersUseCase: GetMembersUseCase,
    private val getBlocksUseCase: GetBlocksUseCase,
    private val events: PublishRoomEventPort,
    private val localEvents: ApplicationEventPublisher,
    private val clock: Clock,
) : OpenRoomUseCase,
    GetRoomUseCase,
    JoinRoomUseCase,
    LeaveRoomUseCase,
    ManageRoomUseCase,
    MuteRoomUseCase,
    ChooseReminderUseCase,
    GetPresenceUseCase,
    GetRoomAudienceUseCase,
    RefreshRoomsUseCase,
    MessageSequenceUseCase {

    @Transactional
    override fun open(command: OpenRoomCommand): RoomDetailResult {
        getMembersUseCase.holdActive(command.ownerId)
        val room = Room.open(newId(), command.name, command.ownerId, clock.instant())
        saveRoomPort.save(room)
        log.info("room opened: id={}", room.id)
        return room.toDetail(command.ownerId)
    }

    override fun getRoom(roomId: UUID, memberId: UUID): RoomDetailResult = loadRoomPort.findById(roomId).visibleTo(memberId).toDetail(memberId)

    override fun listMyRooms(query: ListMyRoomsQuery): RoomListResult {
        // 한 개 더 읽어서 다음 페이지가 있는지 본다
        val rooms = loadRoomPort.findByMember(query.memberId, query.cursor ?: RoomCursor.START, query.size + 1)
        val page = rooms.take(query.size)
        return RoomListResult(page.toSummaries(query.memberId), page.lastOrNull()?.takeIf { rooms.size > query.size }?.let { RoomCursor(it.lastActiveAt, it.id) })
    }

    override fun getInvitation(inviteCode: String): InvitationResult {
        val room = loadRoomPort.findByInviteCode(InviteCode(inviteCode)) ?: throw RoomNotFoundException()
        return InvitationResult(room.name, getMembersUseCase.getNickname(room.ownerId), room.participants.size)
    }

    @Transactional
    override fun join(inviteCode: String, memberId: UUID): RoomDetailResult {
        // 방보다 먼저 잠근다. 탈퇴도 회원, 방 순서로 잠근다
        getMembersUseCase.holdActive(memberId)
        val room = loadRoomPort.findByInviteCodeForUpdate(InviteCode(inviteCode)) ?: throw RoomNotFoundException()
        val joined = room.join(memberId, clock.instant())
        if (joined !== room) {
            saveRoomPort.update(joined)
            events.joined(room.id, memberId)
        }
        return joined.toDetail(memberId)
    }

    @Transactional
    override fun leave(roomId: UUID, memberId: UUID) {
        loadRoomPort.findByIdForUpdate(roomId).visibleTo(memberId).removeLeaving(memberId)
    }

    @Transactional
    override fun leaveAll(memberId: UUID) = loadRoomPort.findIdsByMember(memberId).forEach { roomId ->
        // 잠그기 전에 내보내졌거나 방이 없어졌으면 할 일이 없다
        loadRoomPort.findByIdForUpdate(roomId)?.takeIf { it.hasParticipant(memberId) }?.removeLeaving(memberId)
    }

    private fun Room.removeLeaving(memberId: UUID) {
        leave(memberId)?.let(saveRoomPort::update) ?: close(this)
        events.left(id, participants.filter { it.memberId == memberId })
        log.info("room left: id={}", id)
    }

    @Transactional
    override fun delete(roomId: UUID, requesterId: UUID) {
        val room = loadRoomPort.findByIdForUpdate(roomId).visibleTo(requesterId)
        room.requireOwner(requesterId)
        close(room)
        events.left(roomId, room.participants)
        log.info("room deleted: id={}", roomId)
    }

    // 메시지는 방과 함께 지워지므로, 거기 딸린 것을 찾을 수 있게 먼저 알린다
    private fun close(room: Room) {
        localEvents.publishEvent(RoomClosed(room.id))
        saveRoomPort.delete(room)
    }

    @Transactional
    override fun removeParticipant(roomId: UUID, memberId: UUID, requesterId: UUID): RoomDetailResult {
        val room = loadRoomPort.findByIdForUpdate(roomId).visibleTo(requesterId)
        val removed = room.remove(memberId, requesterId)
        saveRoomPort.update(removed)
        events.left(roomId, room.participants.filter { it.memberId == memberId })
        log.info("participant removed: roomId={}", roomId)
        return removed.toDetail(requesterId)
    }

    @Transactional
    override fun rename(roomId: UUID, name: String, requesterId: UUID): RoomDetailResult {
        val room = loadRoomPort.findByIdForUpdate(roomId).visibleTo(requesterId)
        val renamed = room.rename(name, requesterId)
        if (renamed.name != room.name) {
            saveRoomPort.update(renamed)
            events.renamed(roomId)
        }
        return renamed.toDetail(requesterId)
    }

    @Transactional
    override fun handOver(roomId: UUID, memberId: UUID, requesterId: UUID): RoomDetailResult {
        val room = loadRoomPort.findByIdForUpdate(roomId).visibleTo(requesterId)
        val handedOver = room.handOver(memberId, requesterId)
        if (handedOver.ownerId != room.ownerId) {
            saveRoomPort.update(handedOver)
            events.ownerChanged(roomId)
            log.info("room handed over: id={}", roomId)
        }
        return handedOver.toDetail(requesterId)
    }

    @Transactional
    override fun setMuted(roomId: UUID, memberId: UUID, muted: Boolean) {
        if (!saveRoomPort.setMuted(roomId, memberId, muted)) throw RoomNotFoundException()
    }

    @Transactional
    override fun setReminder(roomId: UUID, memberId: UUID, reminder: Reminder) {
        if (!saveRoomPort.setReminder(roomId, memberId, reminder)) throw RoomNotFoundException()
    }

    @Transactional
    override fun renewInviteCode(roomId: UUID, requesterId: UUID): RoomDetailResult {
        val renewed = loadRoomPort.findByIdForUpdate(roomId).visibleTo(requesterId).renewInviteCode(requesterId)
        saveRoomPort.update(renewed)
        return renewed.toDetail(requesterId)
    }

    // 참여자를 읽은 뒤에 탈퇴가 끼어들면, 사람은 보이는데 그 사람이 한 차단은 없는 답이 나간다. 한 시점의 것만 읽는다
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun getPresence(roomId: UUID): PresenceResult {
        val room = loadRoomPort.findById(roomId) ?: return PresenceResult(emptyList(), emptyList(), null, "", 0, 0, 0, emptyList())
        val readSeqs = loadRoomPort.findReadSeqs(roomId)
        val offIds = readReceiptsPort.findOffAmong(room.participants.map { it.memberId })
        // 읽음 표시를 끈 사람은 아무것도 읽지 않은 것으로 답한다. 빼면 남은 사람만으로 "모두 읽음" 이 된다
        val reads = room.participants.map {
            val off = it.memberId in offIds
            ReadResult(it.memberId, it.joinedSeq, if (off) it.joinedSeq else maxOf(it.joinedSeq, readSeqs[it.memberId] ?: 0), off)
        }
        return PresenceResult(room.participants, getBlocksUseCase.getAmong(room.participants.map { it.memberId }), room.ownerId, room.name, room.lastMessageSeq, room.deletedMessageCount, room.reactionChangeCount, reads)
    }

    override fun getAudience(roomId: UUID): RoomAudienceResult {
        val room = loadRoomPort.findById(roomId) ?: return RoomAudienceResult("", emptyMap())
        return RoomAudienceResult(room.name, loadRoomPort.findReminders(roomId) - loadRoomPort.findMutedIds(roomId))
    }

    private fun Room.audience(): List<UUID> = participants.map { it.memberId } - loadRoomPort.findMutedIds(id)

    @Transactional
    override fun refreshShared(memberId: UUID, otherId: UUID) = loadRoomPort.findIdsByMember(memberId).intersect(loadRoomPort.findIdsByMember(otherId).toSet()).forEach(events::visibilityChanged)

    override fun getRange(roomId: UUID, memberId: UUID): MessageRangeResult = loadRoomPort.findById(roomId).visibleTo(memberId).rangeFor(memberId)

    @Transactional(propagation = Propagation.MANDATORY)
    override fun hold(roomId: UUID) {
        loadRoomPort.findByIdForUpdate(roomId) ?: throw RoomNotFoundException()
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun hold(roomId: UUID, memberId: UUID): MessageRangeResult = loadRoomPort.findByIdForUpdate(roomId).visibleTo(memberId).rangeFor(memberId)

    @Transactional(propagation = Propagation.MANDATORY)
    override fun countDeleted(roomId: UUID) {
        saveRoomPort.update((loadRoomPort.findByIdForUpdate(roomId) ?: throw RoomNotFoundException()).messageDeleted())
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun countMessageChange(roomId: UUID) {
        saveRoomPort.update((loadRoomPort.findByIdForUpdate(roomId) ?: throw RoomNotFoundException()).messageChanged())
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun next(roomId: UUID, memberId: UUID, automatic: Boolean): NextMessageResult {
        val room = loadRoomPort.findByIdForUpdate(roomId).visibleTo(memberId).nextMessage(clock.instant())
        saveRoomPort.update(room)
        if (!automatic) saveRoomPort.raiseReadSeq(roomId, memberId, room.lastMessageSeq)
        val recipientIds = if (automatic) room.audience() else room.audience() - memberId
        return NextMessageResult(room.lastMessageSeq, room.rangeFor(memberId).joinedSeq, room.name, room.participants.map { it.memberId } - memberId, recipientIds)
    }

    @Transactional
    override fun markRead(roomId: UUID, memberId: UUID, seq: Long): Boolean {
        val raised = saveRoomPort.raiseReadSeq(roomId, memberId, seq)
        if (!raised) loadRoomPort.findById(roomId).visibleTo(memberId)
        return raised && readReceiptsPort.findOffAmong(listOf(memberId)).isEmpty()
    }

    private fun List<Room>.toSummaries(memberId: UUID): List<RoomSummaryResult> {
        val states = loadRoomPort.findStates(memberId, map { it.id })
        return map { room ->
            val state = states[room.id]
            RoomSummaryResult(room, room.unreadCount(memberId, state?.readSeq ?: 0), state?.muted == true)
        }
    }

    private fun Room.rangeFor(memberId: UUID) = MessageRangeResult(participants.first { it.memberId == memberId }.joinedSeq, deletedMessageCount, reactionChangeCount)

    private fun Room?.visibleTo(memberId: UUID): Room = this?.takeIf { it.hasParticipant(memberId) } ?: throw RoomNotFoundException()

    private fun Room.toDetail(viewerId: UUID): RoomDetailResult {
        val memberIds = participants.map { it.memberId }
        // 방금 만들거나 들어온 방은 아직 없어 처음 값으로 읽는다
        val state = loadRoomPort.findStates(viewerId, listOf(id))[id]
        return RoomDetailResult(this, getMembersUseCase.getNicknames(memberIds), getBlocksUseCase.getBlockedBy(viewerId, memberIds), state?.muted == true, state?.reminder ?: Reminder.DEFAULT)
    }

    private companion object {
        private val log = LoggerFactory.getLogger(RoomService::class.java)
    }
}
