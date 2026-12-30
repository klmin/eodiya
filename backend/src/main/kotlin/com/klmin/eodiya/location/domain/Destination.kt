package com.klmin.eodiya.location.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.time.Duration
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 도착하면 방에 알리려고 정한 곳. 집일 수도 있으므로 정한 사람에게만 보이고, 로그에 남지 않게 toString 을 가린다.
 * deviceId 는 정한 기기(로그인 세션)다. 집에 켜 둔 다른 기기의 위치로 도착한 것이 되지 않게 이 기기의 위치만 본다.
 */
data class Destination(val latitude: Double, val longitude: Double, val deviceId: String) {
    init {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) throw DomainValidationException("위치 값이 올바르지 않습니다.")
    }

    /** 오차가 크면 멀리서도 도착한 것으로 잡힐 수 있어 믿지 않는다. */
    fun isReachedBy(coordinate: Coordinate, deviceId: String): Boolean = deviceId == this.deviceId && coordinate.accuracy <= MAX_ACCURACY_METERS && distanceTo(coordinate) <= RADIUS_METERS

    private fun distanceTo(coordinate: Coordinate): Double {
        val a = sin((coordinate.latitude - latitude).radians / 2).pow(2) +
            cos(latitude.radians) * cos(coordinate.latitude.radians) * sin((coordinate.longitude - longitude).radians / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(a.coerceAtMost(1.0)))
    }

    override fun toString() = "Destination(****)"

    companion object {
        /** 켜 둔 채 잊은 목적지가 계속 남지 않게 한다. */
        val MAX_AGE: Duration = Duration.ofDays(1)
        private const val RADIUS_METERS = 150.0
        private const val MAX_ACCURACY_METERS = 100.0
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        private val Double.radians get() = this * PI / 180
    }
}
