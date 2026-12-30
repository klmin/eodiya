package com.klmin.eodiya.location.domain

import com.klmin.eodiya.common.error.DomainValidationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class DestinationTest {

    private val gangnam = Destination(37.49791, 127.02761)

    @Test
    fun isReachedNearbyWithATrustworthyPosition() {
        // 위도 0.001도는 약 111m
        assertThat(gangnam.isReachedBy(Coordinate(37.49891, 127.02761, 30.0))).isTrue()
        assertThat(gangnam.isReachedBy(Coordinate(37.49991, 127.02761, 30.0))).isFalse()
        assertThat(gangnam.isReachedBy(Coordinate(37.49791, 127.02761, 2_000.0))).isFalse()
    }

    @Test
    fun measuresAcrossTheDateLine() {
        assertThat(Destination(0.0, 179.9999).isReachedBy(Coordinate(0.0, -179.9999, 10.0))).isTrue()
        assertThat(Destination(0.0, 0.0).isReachedBy(Coordinate(0.0, 180.0, 10.0))).isFalse()
    }

    @Test
    fun rejectsInvalidValuesAndHidesItself() {
        assertThatThrownBy { Destination(Double.NaN, 0.0) }.isInstanceOf(DomainValidationException::class.java)
        assertThat(gangnam.toString()).doesNotContain("37", "127")
    }
}
