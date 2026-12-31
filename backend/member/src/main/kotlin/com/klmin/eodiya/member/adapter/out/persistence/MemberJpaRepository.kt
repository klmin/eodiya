package com.klmin.eodiya.member.adapter.out.persistence

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface MemberJpaRepository : JpaRepository<MemberJpaEntity, UUID> {
    fun findByIssuerAndSubject(issuer: String, subject: String): MemberJpaEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MemberJpaEntity m where m.id = :id and m.withdrawnAt is null")
    fun findActiveForUpdate(id: UUID): MemberJpaEntity?

    /** 넣은 행 수. 그 계정의 회원이 이미 있으면 0 */
    @Modifying
    @Query(
        """
        insert into MemberJpaEntity (id, issuer, subject, nickname, createdAt)
        values (:id, :issuer, :subject, :nickname, :createdAt)
        on conflict (issuer, subject) do nothing
        """,
    )
    fun insertIfAccountUnused(id: UUID, issuer: String, subject: String, nickname: String, createdAt: Instant): Int
}
