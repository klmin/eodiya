package com.klmin.eodiya.location.domain

import java.time.Duration
import java.time.Instant

/** 마지막으로 받은 위치. 새 위치가 오지 않으면 expiresAt 에 사라진다. */
data class LiveLocation(val coordinate: Coordinate, val receivedAt: Instant, val expiresAt: Instant) {
    companion object {
        val MAX_AGE: Duration = Duration.ofMinutes(5)
    }
}
