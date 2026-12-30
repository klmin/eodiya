package com.klmin.eodiya.push.adapter.out.persistence

import com.klmin.eodiya.push.application.port.out.PushSubscriptionPort
import com.klmin.eodiya.push.domain.PushSubscription
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

@Component
internal class PushSubscriptionPersistenceAdapter(private val repository: PushSubscriptionJpaRepository) : PushSubscriptionPort {

    override fun save(loginId: String, memberId: UUID, subscription: PushSubscription, expiresAt: Instant) {
        // 끝난 로그인이면 아무것도 바꾸지 않는다. 같은 브라우저로 새로 로그인한 사람의 구독도 건드리지 않는다
        val saved = with(subscription) { repository.saveUnlessEnded(loginId, memberId, endpoint, p256dh, auth, expiresAt) }
        if (saved > 0) repository.deleteOthersOf(subscription.endpoint, loginId)
    }

    override fun close(loginId: String, memberId: UUID, rememberUntil: Instant) = repository.end(loginId, memberId, rememberUntil)

    override fun remove(loginId: String) = repository.deleteActive(loginId)

    override fun remove(loginId: String, subscription: PushSubscription) = repository.deleteExactly(loginId, subscription.endpoint)

    override fun removeExpired(now: Instant) = repository.deleteExpired(now)

    override fun findByMember(memberId: UUID, now: Instant): Map<String, PushSubscription> = repository
        .findByMemberIdAndEndpointNotNullAndExpiresAtAfter(memberId, now)
        .associate { it.loginId to PushSubscription(it.endpoint!!, it.p256dh!!, it.auth!!) }
}
