package com.klmin.eodiya.room.adapter.out.persistence

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Limit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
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
        where p.memberId = :memberId and (:before is null or r.id < :before)
        order by r.id desc
        """,
    )
    fun findByMember(memberId: UUID, before: UUID?, limit: Limit): List<RoomJpaEntity>
}
