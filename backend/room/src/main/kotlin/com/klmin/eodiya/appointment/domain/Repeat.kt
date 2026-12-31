package com.klmin.eodiya.appointment.domain

import java.time.DayOfWeek
import java.time.ZonedDateTime

enum class Repeat(val label: String) {
    DAILY("매일"),
    WEEKDAYS("평일마다"),
    WEEKLY("매주"),
    ;

    fun after(time: ZonedDateTime): ZonedDateTime = when (this) {
        DAILY -> time.plusDays(1)
        WEEKDAYS -> generateSequence(time.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek !in WEEKEND }
        WEEKLY -> time.plusWeeks(1)
    }

    private companion object {
        val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    }
}
