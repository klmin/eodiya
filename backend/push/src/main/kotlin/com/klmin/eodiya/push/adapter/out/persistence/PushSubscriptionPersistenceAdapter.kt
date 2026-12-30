package com.klmin.eodiya.push.adapter.out.persistence

import com.klmin.eodiya.push.application.port.out.PushSubscriptionPort
import com.klmin.eodiya.push.domain.PushSubscription
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

@Component
internal class PushSubscriptionPersistenceAdapter(private val jdbcClient: JdbcClient) : PushSubscriptionPort {

    override fun save(loginId: String, memberId: UUID, subscription: PushSubscription, expiresAt: Instant) {
        // 끝난 로그인(endpoint 가 빈 줄)이면 아무것도 바꾸지 않는다. 같은 브라우저로 새로 로그인한 사람의 구독도 건드리지 않는다
        val saved = jdbcClient.sql(
            """
            insert into push_subscriptions (login_id, member_id, endpoint, p256dh, auth, expires_at) values (?, ?, ?, ?, ?, ?)
            on conflict (login_id) do update
            set endpoint = excluded.endpoint, p256dh = excluded.p256dh, auth = excluded.auth, expires_at = excluded.expires_at
            where push_subscriptions.endpoint is not null
            """,
        ).params(loginId, memberId, subscription.endpoint, subscription.p256dh, subscription.auth, Timestamp.from(expiresAt)).update()
        if (saved > 0) jdbcClient.sql("delete from push_subscriptions where endpoint = ? and login_id <> ?").params(subscription.endpoint, loginId).update()
    }

    override fun close(loginId: String, memberId: UUID, rememberUntil: Instant) {
        jdbcClient.sql(
            """
            insert into push_subscriptions (login_id, member_id, expires_at) values (?, ?, ?)
            on conflict (login_id) do update set endpoint = null, p256dh = null, auth = null, expires_at = excluded.expires_at
            """,
        ).params(loginId, memberId, Timestamp.from(rememberUntil)).update()
    }

    override fun remove(loginId: String) {
        jdbcClient.sql("delete from push_subscriptions where login_id = ? and endpoint is not null").param(loginId).update()
    }

    override fun remove(loginId: String, subscription: PushSubscription) {
        jdbcClient.sql("delete from push_subscriptions where login_id = ? and endpoint = ?").params(loginId, subscription.endpoint).update()
    }

    override fun removeExpired(now: Instant) {
        jdbcClient.sql("delete from push_subscriptions where expires_at <= ?").param(Timestamp.from(now)).update()
    }

    override fun findByMember(memberId: UUID, now: Instant): Map<String, PushSubscription> = jdbcClient
        .sql("select login_id, endpoint, p256dh, auth from push_subscriptions where member_id = ? and endpoint is not null and expires_at > ?")
        .params(memberId, Timestamp.from(now))
        .query { rs, _ -> rs.getString(1) to PushSubscription(rs.getString(2), rs.getString(3), rs.getString(4)) }
        .list()
        .toMap()
}
