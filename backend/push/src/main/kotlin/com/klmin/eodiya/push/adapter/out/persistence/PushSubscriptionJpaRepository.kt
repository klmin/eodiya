package com.klmin.eodiya.push.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface PushSubscriptionJpaRepository : JpaRepository<PushSubscriptionJpaEntity, String> {
    /** 저장한 행 수. 끝난 로그인이면 0 */
    @Modifying
    @Query(
        """
        insert into PushSubscriptionJpaEntity as s (loginId, memberId, endpoint, p256dh, auth, expiresAt)
        values (:loginId, :memberId, :endpoint, :p256dh, :auth, :expiresAt)
        on conflict (loginId) do update
        set endpoint = excluded.endpoint, p256dh = excluded.p256dh, auth = excluded.auth, expiresAt = excluded.expiresAt
        where s.endpoint is not null
        """,
    )
    fun saveUnlessEnded(loginId: String, memberId: UUID, endpoint: String, p256dh: String, auth: String, expiresAt: Instant): Int

    @Modifying
    @Query(
        """
        insert into PushSubscriptionJpaEntity (loginId, memberId, expiresAt) values (:loginId, :memberId, :rememberUntil)
        on conflict (loginId) do update set endpoint = null, p256dh = null, auth = null, expiresAt = excluded.expiresAt
        """,
    )
    fun end(loginId: String, memberId: UUID, rememberUntil: Instant)

    @Modifying
    @Query("delete from PushSubscriptionJpaEntity s where s.endpoint = :endpoint and s.loginId <> :loginId")
    fun deleteOthersOf(endpoint: String, loginId: String)

    @Modifying
    @Query("delete from PushSubscriptionJpaEntity s where s.loginId = :loginId and s.endpoint is not null")
    fun deleteActive(loginId: String)

    @Modifying
    @Query("delete from PushSubscriptionJpaEntity s where s.loginId = :loginId and s.endpoint = :endpoint")
    fun deleteExactly(loginId: String, endpoint: String)

    @Modifying
    @Query("delete from PushSubscriptionJpaEntity s where s.expiresAt <= :now")
    fun deleteExpired(now: Instant)

    fun findByMemberIdAndEndpointNotNullAndExpiresAtAfter(memberId: UUID, now: Instant): List<PushSubscriptionJpaEntity>
}
