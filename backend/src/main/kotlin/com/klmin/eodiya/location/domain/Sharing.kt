package com.klmin.eodiya.location.domain

import java.time.Instant
import java.util.UUID

/** 회원이 한 방에서 위치 공유를 켠 상태. expiresAt 이 null 이면 끌 때까지. */
data class Sharing(val roomId: UUID, val memberId: UUID, val expiresAt: Instant?) {
    fun isActive(now: Instant): Boolean = expiresAt == null || now < expiresAt
}
