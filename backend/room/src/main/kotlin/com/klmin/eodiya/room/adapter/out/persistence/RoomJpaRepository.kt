package com.klmin.eodiya.room.adapter.out.persistence

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Limit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface RoomJpaRepository : JpaRepository<RoomJpaEntity, UUID> {
    fun findByInviteCode(inviteCode: String): RoomJpaEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RoomJpaEntity r where r.id = :id")
    fun findByIdForUpdate(id: UUID): RoomJpaEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RoomJpaEntity r where r.inviteCode = :inviteCode")
    fun findByInviteCodeForUpdate(inviteCode: String): RoomJpaEntity?

    @Query(
        """
        select r from RoomJpaEntity r join r.participants p
        where p.memberId = :memberId and (r.lastActiveAt < :lastActiveAt or (r.lastActiveAt = :lastActiveAt and r.id < :id))
        order by r.lastActiveAt desc, r.id desc
        """,
    )
    fun findByMember(memberId: UUID, lastActiveAt: Instant, id: UUID, limit: Limit): List<RoomJpaEntity>

    // 읽을 때마다 방을 잠그지 않도록 엔티티를 거치지 않고 한 문장으로 올린다. read_seq, muted, reminder 는 엔티티에 없다
    @Modifying
    @Query(
        """
        update room_participants p set read_seq = least(:seq, r.last_message_seq)
        from rooms r where r.id = p.room_id and p.room_id = :roomId and p.member_id = :memberId and p.read_seq < least(:seq, r.last_message_seq)
        """,
        nativeQuery = true,
    )
    fun raiseReadSeq(roomId: UUID, memberId: UUID, seq: Long): Int

    @Modifying
    @Query("update room_participants set muted = :muted where room_id = :roomId and member_id = :memberId", nativeQuery = true)
    fun setMuted(roomId: UUID, memberId: UUID, muted: Boolean): Int

    @Modifying
    @Query("update room_participants set reminder = :reminder where room_id = :roomId and member_id = :memberId", nativeQuery = true)
    fun setReminder(roomId: UUID, memberId: UUID, reminder: String): Int
}
