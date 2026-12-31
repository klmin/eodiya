package com.klmin.eodiya.appointment.domain

import com.klmin.eodiya.common.error.DomainValidationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class AppointmentTest {

    @Test
    fun rejectsBadPlaceAndTime() {
        listOf("", " ", "\u0000", "가".repeat(51)).forEach {
            assertThatThrownBy { set(place = it) }.isInstanceOf(DomainValidationException::class.java)
        }
        listOf(Duration.ZERO, Duration.ofMinutes(-1), Duration.ofDays(366)).forEach {
            assertThatThrownBy { set(after = it) }.isInstanceOf(DomainValidationException::class.java)
        }
        assertThat(set(place = " 강남역 ").place).isEqualTo("강남역")
    }

    @Test
    fun remindsOnlyWhenThereIsTimeLeftToRemind() {
        assertThat(set(after = Duration.ofMinutes(31)).reminded).isFalse()
        assertThat(set(after = Duration.ofMinutes(30)).reminded).isTrue()
    }

    @Test
    fun afterItStartsOnlyThePlaceChanges() {
        val started = set(after = Duration.ofHours(1))
        val now = started.startsAt.plusSeconds(60)

        assertThat(Appointment.set(started.roomId, "홍대입구역", started.startsAt, now, started).place).isEqualTo("홍대입구역")
        assertThatThrownBy { Appointment.set(started.roomId, "강남역", started.startsAt.plusSeconds(1), now, started) }
            .isInstanceOf(DomainValidationException::class.java)
    }

    @Test
    fun describesTheTimeInTheZoneOfWhoSetIt() {
        assertThat(set(after = Duration.ofMinutes(630)).describe(ZoneId.of("Asia/Seoul"))).isEqualTo("1월 1일 (목) 오후 7:30, 강남역")
    }

    @Test
    fun isKeptForAWhileAfterItStarts() {
        val appointment = set(after = Duration.ofHours(1))
        val over = appointment.startsAt + Appointment.KEPT_AFTER_START

        assertThat(appointment.isOver(over.minusSeconds(1))).isFalse()
        assertThat(appointment.isOver(over)).isTrue()
    }

    private fun set(place: String = "강남역", after: Duration = Duration.ofHours(1)) = Appointment.set(UUID.randomUUID(), place, NOW + after, NOW)

    private companion object {
        val NOW: Instant = Instant.parse("2026-01-01T00:00:00Z")
    }
}
