package com.klmin.eodiya.appointment.adapter.`in`.web

import com.klmin.eodiya.appointment.domain.Appointment
import com.klmin.eodiya.appointment.domain.Repeat
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * 약속을 iCalendar(RFC 5545) 로 쓴다.
 *
 * 이번 것과 그 뒤의 되풀이를 따로 적는다. 이번만 시각을 옮겼거나 평일 약속을 주말에 시작해도 규칙과 어긋나지 않는다.
 */
internal object AppointmentCalendar {
    const val MEDIA_TYPE = "text/calendar;charset=UTF-8"

    private val LOCAL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    private val OFFSET = DateTimeFormatter.ofPattern("xx")
    private val CONTROLS = Regex("\\p{Cntrl}")
    private const val LINE_MAX_BYTES = 75

    /** 시각을 하나씩 적을 때 어디까지 적는지. */
    private val LISTED_FOR: Period = Period.ofYears(1)

    fun write(roomName: String, appointment: Appointment, now: Instant): String = with(appointment) {
        val first = following().firstOrNull()
        // 서머타임이 있으면 캘린더마다 밀리는 날과 바뀌는 때를 다르게 셀 수 있어, 규칙 대신 시각을 하나씩 적는다
        val steady = first != null && zone.rules.nextTransition(timeOn(first)) == null
        buildList {
            add("BEGIN:VCALENDAR")
            add("VERSION:2.0")
            add("PRODID:-//eodiya//appointment//KO")
            if (steady) addAll(timeZone())
            addAll(event("$roomId-$day", roomName, place, now, "DTSTART:${UTC.format(startsAt)}"))
            if (first != null) addAll(event("$roomId", roomName, place, now, *(if (steady) rule(first) else times()).toTypedArray()))
            add("END:VCALENDAR")
        }.joinToString("") { fold(it) + "\r\n" }
    }

    private fun event(id: String, roomName: String, place: String, now: Instant, vararg time: String) = listOf(
        "BEGIN:VEVENT",
        "UID:$id@eodiya",
        "DTSTAMP:${UTC.format(now)}",
        *time,
        "DURATION:PT1H",
        "SUMMARY:${escape(roomName)}",
        "LOCATION:${escape(place)}",
        "END:VEVENT",
    )

    private fun Appointment.rule(first: LocalDate): List<String> {
        val every = when (checkNotNull(repeat)) {
            Repeat.DAILY -> "FREQ=DAILY"
            Repeat.WEEKDAYS -> "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
            Repeat.WEEKLY -> "FREQ=WEEKLY"
        }
        return listOf("DTSTART;TZID=${zone.tzid}:${LOCAL.format(first.atTime(localTime))}", "RRULE:$every${until?.let { ";UNTIL=${UTC.format(timeOn(it))}" }.orEmpty()}")
    }

    private fun Appointment.times(): List<String> {
        val times = following().takeWhile { it <= day + LISTED_FOR }.map { UTC.format(timeOn(it)) }.toList()
        return listOfNotNull("DTSTART:${times.first()}", times.drop(1).takeIf { it.isNotEmpty() }?.joinToString(",", prefix = "RDATE:"))
    }

    private fun Appointment.timeZone(): List<String> {
        val offset = OFFSET.format(zone.rules.getOffset(startsAt))
        return listOf("BEGIN:VTIMEZONE", "TZID:${zone.tzid}", "BEGIN:STANDARD", "DTSTART:19700101T000000", "TZOFFSETFROM:$offset", "TZOFFSETTO:$offset", "END:STANDARD", "END:VTIMEZONE")
    }

    /** "+09:00" 같은 시간대의 콜론은 값의 시작으로 읽힌다. */
    private val ZoneId.tzid get() = id.replace(":", "")

    /** 사람이 쓴 글이 다른 항목이 되지 않게 한다. */
    private fun escape(text: String) = text.replace(CONTROLS, " ").replace(Regex("[\\\\;,]")) { "\\${it.value}" }

    /** 한 줄은 75바이트까지다. 이어지는 줄은 빈칸으로 시작하고, 글자 가운데를 자르지 않는다. */
    private fun fold(line: String): String = buildString {
        var bytes = 0
        line.codePoints().forEach { codePoint ->
            val char = Character.toString(codePoint)
            val size = char.toByteArray().size
            if (bytes + size > LINE_MAX_BYTES) {
                append("\r\n ")
                bytes = 1
            }
            append(char)
            bytes += size
        }
    }
}
