package com.klmin.eodiya.appointment.adapter.`in`.web

import com.klmin.eodiya.appointment.domain.Appointment
import com.klmin.eodiya.appointment.domain.Repeat
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class AppointmentCalendarTest {

    @Test
    fun writesOneEventInUtc() {
        assertThat(lines(appointment())).containsExactly(
            "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//eodiya//appointment//KO",
            "BEGIN:VEVENT", "UID:$ROOM-2027-01-01@eodiya", "DTSTAMP:20270101T000000Z", "DTSTART:20270101T100000Z", "DURATION:PT1H", "SUMMARY:가족", "LOCATION:강남역", "END:VEVENT",
            "END:VCALENDAR",
        )
    }

    // 2027-01-01 은 금요일이라 평일의 다음은 월요일이다
    @Test
    fun repeatsFromTheNextOneInTheZoneOfWhoSetIt() {
        val lines = lines(appointment(repeat = Repeat.WEEKDAYS, until = LocalDate.of(2027, 1, 8)))

        assertThat(lines).contains("TZID:Asia/Seoul", "TZOFFSETTO:+0900", "DTSTART:20270101T100000Z", "DTSTART;TZID=Asia/Seoul:20270104T190000", "RRULE:FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR;UNTIL=20270108T100000Z")
        assertThat(lines.filter { it.startsWith("UID:") }).doesNotHaveDuplicates().hasSize(2)
        assertThat(lines(appointment(repeat = Repeat.DAILY))).contains("RRULE:FREQ=DAILY")
        // 마지막이면 되풀이하지 않는다
        assertThat(lines(appointment(repeat = Repeat.WEEKLY, until = LocalDate.of(2027, 1, 7)))).noneMatch { it.startsWith("RRULE") }
    }

    @Test
    fun movingOnlyThisOneKeepsTheRest() {
        val moved = appointment(repeat = Repeat.WEEKLY).move(NOW + Duration.ofHours(30), NOW)!!

        assertThat(lines(moved)).contains("UID:$ROOM-2027-01-01@eodiya", "DTSTART:20270102T060000Z", "DTSTART;TZID=Asia/Seoul:20270108T190000")
    }

    // 뉴욕은 2027-03-14 02:30 이 없어 03:30 으로 밀리고, 그날부터 UTC 와 네 시간 차이다
    @Test
    fun listsEachTimeWhereDaylightSavingIsUsed() {
        val startsAt = Instant.parse("2027-01-02T07:30:00Z")
        val calendar = AppointmentCalendar.write("가족", Appointment.set(ROOM, "강남역", startsAt, Repeat.DAILY, ZoneId.of("America/New_York"), NOW), NOW).replace("\r\n ", "")

        assertThat(calendar).doesNotContain("RRULE", "TZID").contains("DTSTART:20270103T073000Z\r\nRDATE:20270104T073000Z,", "20270313T073000Z,20270314T073000Z,20270315T063000Z", "20280102T073000Z\r\n")
        val last = appointment(repeat = Repeat.DAILY, until = LocalDate.of(2027, 1, 2), zone = "America/New_York")
        assertThat(lines(last)).contains("DTSTART:20270103T000000Z").noneMatch { it.startsWith("RDATE") }
    }

    @Test
    fun namesAZoneThatIsOnlyAnOffset() {
        assertThat(lines(appointment(repeat = Repeat.DAILY, zone = "+09:00"))).contains("TZID:+0900", "DTSTART;TZID=+0900:20270102T190000")
    }

    @Test
    fun whatPeopleWroteStaysInsideItsLine() {
        val calendar = AppointmentCalendar.write("a;b\\c\r\nEND:VEVENT", appointment(place = "가, 나" + "👍다".repeat(15)), NOW)

        assertThat(calendar).contains("SUMMARY:a\\;b\\\\c  END:VEVENT\r\n")
        assertThat(calendar.split("\r\n")).allSatisfy { assertThat(it.toByteArray()).hasSizeLessThanOrEqualTo(75) }
        assertThat(calendar.replace("\r\n ", "")).contains("LOCATION:가\\, 나" + "👍다".repeat(15) + "\r\n")
    }

    private fun lines(appointment: Appointment) = AppointmentCalendar.write("가족", appointment, NOW).removeSuffix("\r\n").split("\r\n")

    private fun appointment(place: String = "강남역", repeat: Repeat? = null, until: LocalDate? = null, zone: String = "Asia/Seoul"): Appointment {
        val startsAt = LocalDate.of(2027, 1, 1).atTime(19, 0).atZone(ZoneId.of(zone)).toInstant()
        return Appointment.set(ROOM, place, startsAt, repeat, ZoneId.of(zone), NOW, until = until)
    }

    private companion object {
        val ROOM: UUID = UUID.fromString("0190a000-0000-7000-8000-000000000001")
        val NOW: Instant = Instant.parse("2027-01-01T00:00:00Z")
    }
}
