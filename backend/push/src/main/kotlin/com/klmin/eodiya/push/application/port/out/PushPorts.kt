package com.klmin.eodiya.push.application.port.out

import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import java.time.Instant
import java.util.UUID

interface PushSubscriptionPort {
    /** 끝난 로그인이면 저장하지 않는다. 같은 기기의 예전 구독은 없앤다. */
    fun save(loginId: String, memberId: UUID, subscription: PushSubscription, expiresAt: Instant)

    /** 구독을 지우고, 이 로그인으로는 rememberUntil 까지 다시 저장하지 못하게 한다. */
    fun close(loginId: String, memberId: UUID, rememberUntil: Instant)

    fun remove(loginId: String)

    /** 저장된 구독이 이것일 때만 지운다. 그사이 새로 켠 구독은 남긴다. */
    fun remove(loginId: String, subscription: PushSubscription)

    fun removeExpired(now: Instant)

    /** 로그인 -> 구독. */
    fun findByMember(memberId: UUID, now: Instant): Map<String, PushSubscription>
}

interface SendPushPort {
    val publicKey: String?

    /** 구독이 없어졌으면 false. 그 밖의 실패는 다음 알림에서 다시 시도하면 되므로 true. */
    fun send(subscription: PushSubscription, message: PushMessage): Boolean
}
