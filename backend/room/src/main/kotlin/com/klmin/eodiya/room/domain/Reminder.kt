package com.klmin.eodiya.room.domain

import java.time.Duration

/** 약속을 얼마 전에 알릴지. 오는 데 걸리는 시간이 달라 사람마다 고른다. */
enum class Reminder(val before: Duration) {
    MINUTES_10(Duration.ofMinutes(10)),
    MINUTES_30(Duration.ofMinutes(30)),
    HOUR_1(Duration.ofHours(1)),
    HOURS_2(Duration.ofHours(2)),
    ;

    companion object {
        val DEFAULT = MINUTES_30
        val EARLIEST = entries.maxBy { it.before }
    }
}
