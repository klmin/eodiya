package com.klmin.eodiya.appointment.domain

import java.time.DayOfWeek
import java.time.LocalDate

enum class Repeat(val label: String) {
    DAILY("매일"),
    WEEKDAYS("평일마다"),
    WEEKLY("매주"),
    ;

    fun after(date: LocalDate): LocalDate = when (this) {
        DAILY -> date.plusDays(1)
        WEEKDAYS -> generateSequence(date.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek !in WEEKEND }
        WEEKLY -> date.plusWeeks(1)
    }

    private companion object {
        val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    }
}
