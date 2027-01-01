package com.klmin.eodiya.appointment.adapter.`in`.web

import com.klmin.eodiya.appointment.domain.Appointment
import com.klmin.eodiya.appointment.domain.Repeat
import java.time.Instant
import java.time.LocalDateTime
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

    /** 서머타임이 바뀌는 때를 적어 두는 기간. 그 뒤는 캘린더가 시간대 이름으로 안다. */
    private val ZONE_KNOWN_FOR: Period = Period.ofYears(5)

    fun write(roomName: String, appointment: Appointment, now: Instant): String = with(appointment) {
        val following = following()
        buildList {
            add("BEGIN:VCALENDAR")
            add("VERSION:2.0")
            add("PRODID:-//eodiya//appointment//KO")
            if (following != null) addAll(timeZone(zone, following))
            addAll(event("$roomId-$day", roomName, place, now, "DTSTART:${UTC.format(startsAt)}"))
            if (following != null) addAll(event("$roomId", roomName, place, now, "DTSTART;TZID=${zone.tzid}:${LOCAL.format(following)}", "RRULE:${rule()}"))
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

    private fun Appointment.rule(): String {
        val every = when (checkNotNull(repeat)) {
            Repeat.DAILY -> "FREQ=DAILY"
            Repeat.WEEKDAYS -> "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
            Repeat.WEEKLY -> "FREQ=WEEKLY"
        }
        return every + until?.let { ";UNTIL=${UTC.format(it.atTime(localTime).atZone(zone))}" }.orEmpty()
    }

    private fun timeZone(zone: ZoneId, from: LocalDateTime): List<String> {
        val rules = zone.rules
        val start = from.atZone(zone).toInstant()
        val end = from.plus(ZONE_KNOWN_FOR).atZone(zone).toInstant()
        val changes = generateSequence(rules.nextTransition(start)) { rules.nextTransition(it.instant) }.takeWhile { it.instant < end }
        return buildList {
            add("BEGIN:VTIMEZONE")
            add("TZID:${zone.tzid}")
            val offset = rules.getOffset(start)
            addAll(offsetFrom(LocalDateTime.of(1970, 1, 1, 0, 0), offset, offset, rules.isDaylightSavings(start)))
            changes.forEach { addAll(offsetFrom(it.dateTimeBefore, it.offsetBefore, it.offsetAfter, rules.isDaylightSavings(it.instant))) }
            add("END:VTIMEZONE")
        }
    }

    private fun offsetFrom(time: LocalDateTime, before: ZoneOffset, after: ZoneOffset, daylight: Boolean): List<String> {
        val kind = if (daylight) "DAYLIGHT" else "STANDARD"
        return listOf("BEGIN:$kind", "DTSTART:${LOCAL.format(time)}", "TZOFFSETFROM:${OFFSET.format(before)}", "TZOFFSETTO:${OFFSET.format(after)}", "END:$kind")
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
