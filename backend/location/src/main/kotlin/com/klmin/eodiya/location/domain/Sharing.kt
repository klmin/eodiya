package com.klmin.eodiya.location.domain

import java.time.Instant
import java.util.UUID

/**
 * 회원이 한 방에서 위치 공유를 켠 상태. expiresAt 이 null 이면 끌 때까지. destination 은 본인에게만 보여 준다.
 * joinedAt 은 어느 참여에서 켠 것인지다. 나갔다 다시 들어오면 예전에 켠 것은 이어지지 않는다.
 */
data class Sharing(val roomId: UUID, val memberId: UUID, val joinedAt: Instant, val expiresAt: Instant?, val destination: Destination? = null) {
    fun isActive(now: Instant): Boolean = expiresAt == null || now < expiresAt
}
