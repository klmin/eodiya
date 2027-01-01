package com.klmin.eodiya.room.adapter.out.persistence

import com.klmin.eodiya.common.jooq.tables.references.ROOM_PARTICIPANTS
import com.klmin.eodiya.room.application.port.out.LoadRoomPort
import com.klmin.eodiya.room.application.port.out.ParticipantStateResult
import com.klmin.eodiya.room.application.port.out.SaveRoomPort
import com.klmin.eodiya.room.domain.InviteCode
import com.klmin.eodiya.room.domain.Participant
import com.klmin.eodiya.room.domain.Reminder
import com.klmin.eodiya.room.domain.Room
import com.klmin.eodiya.room.domain.RoomCursor
import jakarta.persistence.EntityManager
import org.jooq.DSLContext
import org.springframework.data.domain.Limit
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class RoomPersistenceAdapter(
    private val repository: RoomJpaRepository,
    private val entityManager: EntityManager,
    private val dsl: DSLContext,
) : LoadRoomPort,
    SaveRoomPort {

    override fun findById(id: UUID): Room? = repository.findByIdOrNull(id)?.toDomain()

    override fun findByInviteCode(code: InviteCode): Room? = repository.findByInviteCode(code.value)?.toDomain()

    override fun findByIdForUpdate(id: UUID): Room? = repository.findByIdForUpdate(id)?.toDomain()

    override fun findByInviteCodeForUpdate(code: InviteCode): Room? = repository.findByInviteCodeForUpdate(code.value)?.toDomain()

    // 여러 방을 잠글 때 서로 기다리지 않게 항상 같은 순서로 준다
    override fun findIdsByMember(memberId: UUID): List<UUID> = with(ROOM_PARTICIPANTS) {
        dsl.select(ROOM_ID).from(this).where(MEMBER_ID.eq(memberId)).orderBy(ROOM_ID).fetch { it[ROOM_ID]!! }
    }

    override fun findByMember(memberId: UUID, after: RoomCursor, limit: Int): List<Room> = repository.findByMember(memberId, after.lastActiveAt, after.roomId, Limit.of(limit)).map { it.toDomain() }

    override fun findStates(memberId: UUID, roomIds: Collection<UUID>): Map<UUID, ParticipantStateResult> = with(ROOM_PARTICIPANTS) {
        dsl.select(ROOM_ID, READ_SEQ, MUTED, REMINDER).from(this)
            .where(MEMBER_ID.eq(memberId), ROOM_ID.`in`(roomIds))
            .associate { it[ROOM_ID]!! to ParticipantStateResult(it[READ_SEQ]!!, it[MUTED]!!, Reminder.valueOf(it[REMINDER]!!)) }
    }

    override fun findMutedIds(roomId: UUID): Set<UUID> = with(ROOM_PARTICIPANTS) {
        dsl.select(MEMBER_ID).from(this).where(ROOM_ID.eq(roomId), MUTED.isTrue).fetchSet { it[MEMBER_ID]!! }
    }

    override fun findReminders(roomId: UUID): Map<UUID, Reminder> = with(ROOM_PARTICIPANTS) {
        dsl.select(MEMBER_ID, REMINDER).from(this).where(ROOM_ID.eq(roomId)).associate { it[MEMBER_ID]!! to Reminder.valueOf(it[REMINDER]!!) }
    }

    override fun findReadSeqs(roomId: UUID): Map<UUID, Long> = with(ROOM_PARTICIPANTS) {
        dsl.select(MEMBER_ID, READ_SEQ).from(this).where(ROOM_ID.eq(roomId)).associate { it[MEMBER_ID]!! to it[READ_SEQ]!! }
    }

    override fun setMuted(roomId: UUID, memberId: UUID, muted: Boolean): Boolean = repository.setMuted(roomId, memberId, muted) > 0

    override fun setReminder(roomId: UUID, memberId: UUID, reminder: Reminder): Boolean = repository.setReminder(roomId, memberId, reminder.name) > 0

    override fun raiseReadSeq(roomId: UUID, memberId: UUID, seq: Long): Boolean = repository.raiseReadSeq(roomId, memberId, seq) > 0

    // id 를 앱이 만들어서 repository.save() 는 먼저 SELECT 를 한다. 새 방이 확실하므로 바로 persist 한다
    override fun save(room: Room) = entityManager.persist(room.toEntity())

    override fun update(room: Room) {
        entityOf(room).update(room.name, room.ownerId, room.inviteCode.value, room.participants.toEmbeddables(), room.lastMessageSeq, room.deletedMessageCount, room.reactionChangeCount, room.lastActiveAt)
    }

    override fun delete(room: Room) = repository.delete(entityOf(room))

    // 같은 트랜잭션에서 잠그고 읽은 엔티티가 1차 캐시에서 나온다
    private fun entityOf(room: Room) = checkNotNull(repository.findByIdOrNull(room.id)) { "room not found: ${room.id}" }

    private fun Room.toEntity() = RoomJpaEntity(id, name, ownerId, inviteCode.value, participants.toEmbeddables(), lastMessageSeq, deletedMessageCount, reactionChangeCount, lastActiveAt, createdAt)

    private fun List<Participant>.toEmbeddables() = map { ParticipantEmbeddable(it.memberId, it.joinedAt, it.joinedSeq) }.toSet()

    private fun RoomJpaEntity.toDomain() = Room.restore(
        id,
        name,
        ownerId,
        InviteCode(inviteCode),
        participants.map { Participant(it.memberId, it.joinedAt, it.joinedSeq) }.sortedWith(compareBy(Participant::joinedAt, Participant::memberId)),
        lastMessageSeq,
        deletedMessageCount,
        reactionChangeCount,
        lastActiveAt,
        createdAt,
    )
}
