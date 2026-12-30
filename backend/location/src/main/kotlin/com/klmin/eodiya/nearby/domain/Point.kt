package com.klmin.eodiya.nearby.domain

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin

/** 지도 위의 한 점. 로그나 예외 메시지에 남지 않게 toString 을 가린다. */
data class Point(val latitude: Double, val longitude: Double) {

    /** 소수점 자리를 줄여 뭉뚱그린다. 3자리면 약 100m, 2자리면 약 1km. */
    fun rounded(digits: Int): Point = Point(latitude.rounded(digits), longitude.rounded(digits))

    override fun toString() = "Point(****)"

    companion object {
        /** 가운데 지점. 평균을 바로 내면 날짜 변경선 근처에서 지구 반대편이 나오므로 지구 중심에서 본 방향으로 평균한다. */
        fun midpointOf(points: List<Point>): Point {
            require(points.isNotEmpty()) { "points must not be empty" }
            val x = points.sumOf { cos(it.latitude.radians) * cos(it.longitude.radians) }
            val y = points.sumOf { cos(it.latitude.radians) * sin(it.longitude.radians) }
            val z = points.sumOf { sin(it.latitude.radians) }
            return Point(atan2(z, hypot(x, y)).degrees, atan2(y, x).degrees)
        }

        private val Double.radians get() = this * PI / 180
        private val Double.degrees get() = this * 180 / PI

        private fun Double.rounded(digits: Int): Double = 10.0.pow(digits).let { round(this * it) / it }
    }
}
