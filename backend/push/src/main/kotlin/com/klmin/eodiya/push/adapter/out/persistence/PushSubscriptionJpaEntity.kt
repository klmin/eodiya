package com.klmin.eodiya.push.adapter.out.persistence

import com.klmin.eodiya.push.domain.PushSubscription
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** 로그인 하나의 구독. 끝난 로그인이면 구독이 비어 있다. */
@Entity
@Table(name = "push_subscriptions")
internal class PushSubscriptionJpaEntity(loginId: String, memberId: UUID, endpoint: String?, p256dh: String?, auth: String?, expiresAt: Instant) {

    @Id
    @Column(name = "login_id", length = 64)
    var loginId: String = loginId
        protected set

    @Column(name = "member_id", nullable = false)
    var memberId: UUID = memberId
        protected set

    @Column(length = PushSubscription.ENDPOINT_MAX_LENGTH)
    var endpoint: String? = endpoint
        protected set

    @Column(length = 100)
    var p256dh: String? = p256dh
        protected set

    @Column(length = 30)
    var auth: String? = auth
        protected set

    @Column(name = "expires_at", nullable = false)
    var expiresAt: Instant = expiresAt
        protected set
}
