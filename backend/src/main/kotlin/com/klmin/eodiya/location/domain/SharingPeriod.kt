package com.klmin.eodiya.location.domain

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** 공유를 켤 때 고르는 기간. 켜 둔 것을 잊지 않게 반드시 하나를 고른다. */
enum class SharingPeriod {
    ONE_HOUR,
    TODAY,
    UNTIL_OFF,
    ;

    /** 자동으로 꺼지는 시각. 끌 때까지면 null. */
    fun expiresAt(now: Instant, zone: ZoneId): Instant? = when (this) {
        ONE_HOUR -> now + Duration.ofHours(1)
        TODAY -> now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        UNTIL_OFF -> null
    }
}
