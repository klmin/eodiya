package com.klmin.eodiya.member.adapter.out.persistence

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface MemberJpaRepository : JpaRepository<MemberJpaEntity, UUID> {
    fun findByEmail(email: String): MemberJpaEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MemberJpaEntity m where m.id = :id and m.withdrawnAt is null")
    fun findActiveForUpdate(id: UUID): MemberJpaEntity?

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select m from MemberJpaEntity m where m.id = :id and m.withdrawnAt is null")
    fun findActiveForShare(id: UUID): MemberJpaEntity?

    /** 넣은 행 수. 이미 쓰는 이메일이면 0 */
    @Modifying
    @Query(
        """
        insert into MemberJpaEntity (id, email, passwordHash, nickname, createdAt)
        values (:id, :email, :passwordHash, :nickname, :createdAt)
        on conflict (email) do nothing
        """,
    )
    fun insertIfEmailUnused(id: UUID, email: String, passwordHash: String, nickname: String, createdAt: Instant): Int

    @Modifying
    @Query("update MemberJpaEntity m set m.passwordHash = :passwordHash where m.id = :id")
    fun updatePasswordHash(id: UUID, passwordHash: String)
}
