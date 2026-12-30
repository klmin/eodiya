package com.klmin.eodiya.push.application.port.out

import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import java.util.UUID

interface PushSubscriptionPort {
    fun save(loginSessionId: String, subscription: PushSubscription)

    fun remove(loginSessionId: String)

    /** 로그인 세션 id -> 구독. 지금 로그인되어 있는 기기만 나온다. */
    fun findByMember(memberId: UUID): Map<String, PushSubscription>
}

interface SendPushPort {
    val publicKey: String?

    /** 구독이 없어졌으면 false. 그 밖의 실패는 다음 알림에서 다시 시도하면 되므로 true. */
    fun send(subscription: PushSubscription, message: PushMessage): Boolean
}
