package com.klmin.eodiya.nearby.domain

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class PointTest {

    @Test
    fun midpointIsBetweenThePoints() {
        val middle = Point.midpointOf(listOf(Point(37.50, 127.00), Point(37.52, 127.04)))

        assertThat(middle.latitude).isEqualTo(37.51, within(0.0001))
        assertThat(middle.longitude).isEqualTo(127.02, within(0.0001))
        assertThat(Point.midpointOf(listOf(Point(37.5, 127.0))).rounded(3)).isEqualTo(Point(37.5, 127.0))
    }

    @Test
    fun midpointCrossesTheDateLine() {
        val middle = Point.midpointOf(listOf(Point(0.0, 179.0), Point(0.0, -179.0)))

        assertThat(kotlin.math.abs(middle.longitude)).isEqualTo(180.0, within(0.0001))
    }

    @Test
    fun hidesCoordinates() {
        assertThat("${Point(37.4979, 127.0276)}").doesNotContain("37", "127")
    }
}
