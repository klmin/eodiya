package com.klmin.eodiya.appointment.domain

import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.room.domain.Reminder
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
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
    fun remindsAtEachTimeThatIsStillAhead() {
        val appointment = set(after = Duration.ofMinutes(60))
        fun before(minutes: Long) = appointment.startsAt - Duration.ofMinutes(minutes)
        // 한 시간 전은 이미 지났다
        assertThat(appointment.remindAt).isEqualTo(before(30))
        assertThat(appointment.dueReminders(before(31))).isEmpty()
        assertThat(appointment.dueReminders(before(30))).containsExactly(Reminder.MINUTES_30)
        // 멈춰 있었으면 지나친 것도 같이 알린다
        assertThat(appointment.dueReminders(before(5))).containsExactlyInAnyOrder(Reminder.MINUTES_30, Reminder.MINUTES_10)

        val once = appointment.remind(before(30))
        assertThat(once.remindAt).isEqualTo(before(10))
        assertThat(once.dueReminders(before(10))).containsExactly(Reminder.MINUTES_10)
        assertThat(once.remind(before(10)).remindAt).isNull()
        assertThat(once.remind(before(10)).dueReminders(before(1))).isEmpty()
        assertThat(set(after = Duration.ofMinutes(10)).remindAt).isNull()
    }

    @Test
    fun afterItStartsOnlyThePlaceChanges() {
        val started = set(after = Duration.ofHours(1))
        val now = started.startsAt.plusSeconds(60)

        assertThat(Appointment.set(started.roomId, "홍대입구역", started.startsAt, null, SEOUL, now, started).place).isEqualTo("홍대입구역")
        assertThatThrownBy { Appointment.set(started.roomId, "강남역", started.startsAt.plusSeconds(1), null, SEOUL, now, started) }
            .isInstanceOf(DomainValidationException::class.java)
    }

    @Test
    fun describesTheTimeInTheZoneOfWhoSetIt() {
        assertThat(set(after = Duration.ofMinutes(630)).describe()).isEqualTo("1월 1일 (목) 오후 7:30, 강남역")
        assertThat(set(after = Duration.ofMinutes(630), repeat = Repeat.WEEKLY).describe()).isEqualTo("1월 1일 (목) 오후 7:30, 강남역 (매주)")
    }

    @Test
    fun isKeptForAWhileAfterItStarts() {
        val appointment = set(after = Duration.ofHours(1))
        val over = appointment.startsAt + Appointment.KEPT_AFTER_START

        assertThat(appointment.isOver(over.minusSeconds(1))).isFalse()
        assertThat(appointment.isOver(over)).isTrue()
    }

    @Test
    fun movesToTheNextOneOnlyWhenItRepeats() {
        val once = set()
        assertThat(once.at(once.startsAt)).isSameAs(once)
        assertThat(once.at(once.startsAt + Appointment.KEPT_AFTER_START)).isNull()
        assertThat(once.next(NOW)).isNull()

        val weekly = set(repeat = Repeat.WEEKLY)
        val next = weekly.at(weekly.startsAt + Appointment.KEPT_AFTER_START)!!
        assertThat(next.startsAt).isEqualTo(weekly.startsAt + Duration.ofDays(7))
        assertThat(next.place).isEqualTo(weekly.place)
        assertThat(next.remindAt).isEqualTo(next.startsAt - Duration.ofHours(2))
        // 시작 직전에 넘어가도 아직 알리지 않은 것이다. 넘어간 것은 방에 말하지 않아 알림이 처음이다
        val late = next.startsAt - Duration.ofMinutes(5)
        assertThat(weekly.at(late)!!.dueReminders(late)).containsExactlyInAnyOrder(*Reminder.entries.toTypedArray())
        // 오래 멈춰 있었으면 지나간 것은 건너뛴다
        assertThat(weekly.at(weekly.startsAt + Duration.ofDays(20))!!.startsAt).isEqualTo(weekly.startsAt + Duration.ofDays(21))
    }

    @Test
    fun movesOnlyThisOne() {
        val weekly = set(after = Duration.ofDays(1), repeat = Repeat.WEEKLY)
        val original = weekly.startsAt + Duration.ofDays(7)

        // 날과 시각을 모두 바꿔도, 두 번 옮기거나 장소를 바꿔도 다음은 원래대로다
        val moved = weekly.move(weekly.startsAt + Duration.ofHours(50), NOW)!!
        val again = moved.move(NOW + Duration.ofMinutes(20), NOW)!!
        val elsewhere = Appointment.set(again.roomId, "공원", again.startsAt, Repeat.WEEKLY, SEOUL, NOW, again)
        assertThat(listOf(moved, again, again.remind(NOW), elsewhere).map { it.next(NOW)!!.startsAt }).containsOnly(original)
        assertThat(listOf(moved.remindAt, again.remindAt)).containsExactly(moved.startsAt - Duration.ofHours(2), again.startsAt - Duration.ofMinutes(10))
        assertThat(moved.next(NOW)!!.movedFrom).isNull()
        // 약속 자체를 다른 시각으로 바꾸면 그 시각부터 새로 센다
        val changed = Appointment.set(moved.roomId, "역", moved.startsAt.plusSeconds(60), Repeat.WEEKLY, SEOUL, NOW, moved)
        assertThat(changed.next(NOW)!!.startsAt).isEqualTo(changed.startsAt + Duration.ofDays(7))

        assertThat(weekly.move(weekly.startsAt, NOW)).isSameAs(weekly)
        assertThat(set().move(NOW + Duration.ofHours(2), NOW)).isNull()
        listOf(NOW, original, NOW + Duration.ofDays(366)).forEach {
            assertThatThrownBy { weekly.move(it, NOW) }.isInstanceOf(DomainValidationException::class.java)
        }
    }

    // 이번 것이 끝나 넘어간 뒤에도 다음 것의 알림을 보낼 수 있어야 한다
    @Test
    fun movesOnlyAsFarAsTheNextReminder() {
        val daily = set(after = Duration.ofDays(1), repeat = Repeat.DAILY)
        val next = daily.next(NOW)!!
        val latest = next.startsAt - Reminder.EARLIEST.before - Appointment.KEPT_AFTER_START

        assertThat(daily.move(latest, NOW)!!.at(next.startsAt - Reminder.EARLIEST.before)!!.startsAt).isEqualTo(next.startsAt)
        assertThatThrownBy { daily.move(latest.plusSeconds(1), NOW) }.isInstanceOf(DomainValidationException::class.java)
    }

    @Test
    fun changingTheRepeatOfAMovedOneKeepsTheSameDistance() {
        val weekly = set(after = Duration.ofDays(1), repeat = Repeat.WEEKLY)
        val moved = weekly.move(weekly.startsAt + Duration.ofDays(4), NOW)!!
        fun change(before: Appointment, repeat: Repeat?, startsAt: Instant = before.startsAt) = Appointment.set(before.roomId, "강남역", startsAt, repeat, SEOUL, NOW, before)

        assertThatThrownBy { change(moved, Repeat.DAILY) }.isInstanceOf(DomainValidationException::class.java)
        // 시각을 새로 정하거나, 다음 것과 멀면 된다
        assertThat(change(moved, Repeat.DAILY, moved.startsAt.plusSeconds(60)).movedFrom).isNull()
        assertThat(change(moved, repeat = null).next(NOW)).isNull()
        val near = weekly.move(weekly.startsAt + Duration.ofHours(1), NOW)!!
        assertThat(change(near, Repeat.DAILY).next(NOW)!!.startsAt).isEqualTo(weekly.startsAt + Duration.ofDays(1))
    }

    @Test
    fun theLastOneMovedPastTheLastDayCanStillChangePlace() {
        val startsAt = NOW + Duration.ofDays(1)
        val lastDay = startsAt.atZone(SEOUL).toLocalDate()
        val last = Appointment.set(UUID.randomUUID(), "강남역", startsAt, Repeat.DAILY, SEOUL, NOW, until = lastDay)
        val moved = last.move(startsAt + Duration.ofDays(1), NOW)!!

        val elsewhere = Appointment.set(moved.roomId, "공원", moved.startsAt, Repeat.DAILY, SEOUL, NOW, moved, until = lastDay)
        assertThat(elsewhere.place).isEqualTo("공원")
        assertThat(elsewhere.next(NOW)).isNull()
    }

    @Test
    fun stopsAfterTheLastDay() {
        val firstDay = LocalDate.parse("2026-01-01")
        fun until(day: LocalDate?, repeat: Repeat? = Repeat.DAILY) = Appointment.set(UUID.randomUUID(), "강남역", NOW + Duration.ofHours(1), repeat, SEOUL, NOW, until = day)

        val last = until(firstDay.plusDays(1)).next(NOW)!!
        assertThat(last.until).isEqualTo(firstDay.plusDays(1))
        assertThat(last.next(NOW)).isNull()
        assertThat(last.at(last.startsAt + Appointment.KEPT_AFTER_START)).isNull()
        // 마지막 날이 지나도록 멈춰 있었으면 남은 것이 없다
        assertThat(until(firstDay.plusDays(3)).at(NOW + Duration.ofDays(30))).isNull()
        assertThat(until(firstDay).next(NOW)).isNull()
        assertThat(last.describe()).endsWith("강남역 (매일, 1월 2일까지)")
        assertThat(until(null).isSameAs(until(firstDay))).isFalse()

        listOf({ until(firstDay.minusDays(1)) }, { until(firstDay.plusYears(1).plusDays(1)) }, { until(firstDay, repeat = null) }).forEach {
            assertThatThrownBy { it() }.isInstanceOf(DomainValidationException::class.java)
        }
    }

    // 목요일에서 금요일, 그다음은 월요일. 시간대에 따라 요일이 다르다
    @Test
    fun weekdaysSkipTheWeekend() {
        val thursday = set(repeat = Repeat.WEEKDAYS)
        val friday = thursday.next(NOW)!!
        assertThat(friday.startsAt).isEqualTo(thursday.startsAt + Duration.ofDays(1))
        assertThat(friday.next(NOW)!!.startsAt).isEqualTo(thursday.startsAt + Duration.ofDays(4))
    }

    @Test
    fun repeatsAtTheSameLocalTime() {
        val newYork = ZoneId.of("America/New_York")
        // 2026-03-08 에 서머타임이 시작한다
        val before = Instant.parse("2026-03-07T23:00:00Z")
        val next = Appointment.set(UUID.randomUUID(), "역", before, Repeat.DAILY, newYork, NOW).next(NOW)!!
        assertThat(next.startsAt.atZone(newYork).toLocalTime()).isEqualTo(before.atZone(newYork).toLocalTime())

        // 8일 02:30 은 없는 시각이라 그날만 밀린다
        val missing = Appointment.set(UUID.randomUUID(), "역", Instant.parse("2026-03-07T07:30:00Z"), Repeat.DAILY, newYork, NOW).next(NOW)!!
        assertThat(missing.startsAt).isEqualTo(Instant.parse("2026-03-08T07:30:00Z"))
        assertThat(missing.next(NOW)!!.startsAt).isEqualTo(Instant.parse("2026-03-09T06:30:00Z"))
        // 밀린 날에 장소만 바꿔도 돌아오고, 시각을 바꾸면 그 시각을 따른다
        fun changed(startsAt: Instant) = Appointment.set(missing.roomId, "공원", startsAt, Repeat.DAILY, newYork, Instant.parse("2026-03-08T00:00:00Z"), missing).next(NOW)!!.startsAt
        assertThat(changed(missing.startsAt)).isEqualTo(Instant.parse("2026-03-09T06:30:00Z"))
        assertThat(changed(Instant.parse("2026-03-08T08:00:00Z"))).isEqualTo(Instant.parse("2026-03-09T08:00:00Z"))
    }

    // 서울의 금요일 00:30 은 로스앤젤레스의 목요일이다
    @Test
    fun changingOnlyThePlaceFromAnotherZoneKeepsTheRepeat() {
        val losAngeles = ZoneId.of("America/Los_Angeles")
        val friday = Appointment.set(UUID.randomUUID(), "역", Instant.parse("2026-01-01T15:30:00Z"), Repeat.WEEKDAYS, SEOUL, NOW)
        fun change(startsAt: Instant) = Appointment.set(friday.roomId, "공원", startsAt, Repeat.WEEKDAYS, losAngeles, NOW, friday)

        assertThat(change(friday.startsAt).next(NOW)!!.startsAt).isEqualTo(friday.startsAt + Duration.ofDays(3))
        assertThat(change(friday.startsAt.plusSeconds(60)).zone).isEqualTo(losAngeles)
    }

    private fun set(place: String = "강남역", after: Duration = Duration.ofHours(1), repeat: Repeat? = null) = Appointment.set(UUID.randomUUID(), place, NOW + after, repeat, SEOUL, NOW)

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
        val NOW: Instant = Instant.parse("2026-01-01T00:00:00Z")
    }
}
