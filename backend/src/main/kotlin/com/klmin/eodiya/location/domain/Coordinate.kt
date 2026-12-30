package com.klmin.eodiya.location.domain

import com.klmin.eodiya.common.error.DomainValidationException

/** 좌표. 로그나 예외 메시지에 위치가 남지 않게 toString 을 가린다. accuracy 는 오차 반경(미터). */
data class Coordinate(val latitude: Double, val longitude: Double, val accuracy: Double) {
    init {
        // NaN 은 범위 검사에서 false 라 함께 걸러진다
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0 || accuracy !in 0.0..MAX_ACCURACY) {
            throw DomainValidationException("위치 값이 올바르지 않습니다.")
        }
    }

    override fun toString() = "Coordinate(****)"

    companion object {
        const val MAX_ACCURACY = 100_000.0
    }
}
