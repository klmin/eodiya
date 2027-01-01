package com.klmin.eodiya.appointment.domain

import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.room.domain.Reminder
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 방에서 만나기로 한 곳과 때. 불변이고, 방마다 하나다. 생성은 set(새로 정함) / restore(저장된 것) 로만 한다.
 *
 * 위치 공유와는 별개다. 시간이 되어도 공유를 켜지 않고, 켤지 묻기만 한다 (ADR 0001, 0015).
 */
class Appointment private constructor(
    val roomId: UUID,
    val place: String,
    val startsAt: Instant,
    /** 다음에 알릴 때. 사람마다 고른 때가 달라 여러 번이고, 더 알릴 것이 없으면 null. */
    val remindAt: Instant?,
    /** 한 번뿐이면 null. */
    val repeat: Repeat?,
    /** 때를 정한 사람의 시간대. */
    val zone: ZoneId,
    /** 되풀이할 시각. 서머타임으로 없는 시각이라 하루 밀려도, 그다음 날은 이 시각으로 돌아온다. */
    val localTime: LocalTime,
    /** 되풀이하는 마지막 날. 정해 두지 않았거나 되풀이하지 않으면 null. */
    val until: LocalDate?,
    /** 이번 것만 시각을 옮겼으면 원래 날. 다음 것은 이 날부터 센다. */
    val movedFrom: LocalDate? = null,
) {

    /** 되풀이에서 이번 것의 날. 이번만 옮겼어도 원래 날이다. */
    val day: LocalDate get() = movedFrom ?: startsAt.atZone(zone).toLocalDate()

    fun isSameAs(other: Appointment): Boolean = isSameMeeting(other) && repeat == other.repeat && until == other.until

    /** 가는지 답한 그 만남인가. 되풀이만 바뀐 것은 같은 만남이다. */
    fun isSameMeeting(other: Appointment): Boolean = place == other.place && startsAt == other.startsAt

    /** 지난 약속은 어디에 있었는지의 기록이 되므로 보여 주지도, 남기지도 않는다. */
    fun isOver(now: Instant): Boolean = startsAt + KEPT_AFTER_START <= now

    fun hasStarted(now: Instant): Boolean = startsAt <= now

    /** 방에 남길 말. 시각은 정한 사람의 시간대로 쓴다. */
    fun describe(): String = "${TIME.withZone(zone).format(startsAt)}, $place${repeat?.let { " (${it.label}${until?.let { day -> ", ${DAY.format(day)}까지" }.orEmpty()})" }.orEmpty()}"

    /** 아직 알리지 않았고 알릴 때가 된 것. 서버가 멈춰 있었으면 여럿일 수 있다. */
    fun dueReminders(now: Instant): Set<Reminder> = Reminder.entries.filter { remindAt != null && startsAt - it.before in remindAt..now }.toSet()

    fun remind(now: Instant) = Appointment(roomId, place, startsAt, nextReminder(startsAt, now), repeat, zone, localTime, until, movedFrom)

    /** 지금 보여 줄 약속. 끝났으면 되풀이하는 다음 것이고, 더 없으면 null. */
    fun at(now: Instant): Appointment? = if (isOver(now)) next(now) else this

    /** 이번 것을 건너뛴 다음 약속. 되풀이하지 않거나 마지막이었으면 null. */
    fun next(now: Instant): Appointment? = following()
        .map(::timeOn)
        // 넘어간 것은 방에 말하지 않으므로 이미 지난 때를 고른 사람에게도 알린다
        .map { Appointment(roomId, place, startsAt = it, remindAt = it - Reminder.EARLIEST.before, repeat, zone, localTime, until) }
        .firstOrNull { !it.isOver(now) }

    /** 되풀이에서 이번 것 다음의 날들. 되풀이하지 않거나 마지막이면 비어 있고, 끝나는 날이 없으면 끝이 없다. */
    fun following(): Sequence<LocalDate> = repeat?.let { generateSequence(it.after(day), it::after) }.orEmpty().takeWhile { until == null || it <= until }

    /** 그날의 시각. 서머타임으로 없는 시각이면 밀린다. */
    fun timeOn(date: LocalDate): Instant = date.atTime(localTime).atZone(zone).toInstant()

    /** 이번 것만 시각을 옮긴다. 다음 것은 원래 시각 그대로다. 되풀이하지 않으면 null. */
    fun move(to: Instant, now: Instant): Appointment? {
        if (repeat == null) return null
        if (to == startsAt) return this
        if (to <= now) throw DomainValidationException("지난 시각으로 옮길 수 없습니다.")
        if (to > now + MAX_AHEAD) throw DomainValidationException("약속은 1년 안의 시각이어야 합니다.")
        return Appointment(roomId, place, to, nextReminder(to, now), repeat, zone, localTime, until, movedFrom = day)
            .also { if (it.hidesNext(now)) throw DomainValidationException("다음 약속 5시간 전까지만 옮길 수 있습니다.") }
    }

    /** 이번 것이 끝나야 다음 것으로 넘어간다. 옮긴 것이 다음 것에 너무 가까우면 다음 것이 가려지고 알림도 가지 않는다. */
    private fun hidesNext(now: Instant): Boolean = movedFrom != null && next(now)?.let { startsAt > it.startsAt - Reminder.EARLIEST.before - KEPT_AFTER_START } == true

    companion object {
        const val PLACE_MAX_LENGTH = 50
        val KEPT_AFTER_START: Duration = Duration.ofHours(3)
        private val TIME = DateTimeFormatter.ofPattern("M월 d일 (E) a h:mm", Locale.KOREAN)
        private val DAY = DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN)
        private val MAX_AHEAD: Duration = Duration.ofDays(365)
        private val MAX_REPEATING: Period = Period.ofYears(1)

        /** 이미 지난 때는 빼고 가장 먼저 올 때. */
        private fun nextReminder(startsAt: Instant, now: Instant): Instant? = Reminder.entries.map { startsAt - it.before }.filter { it > now }.minOrNull()

        /** 이미 시작했어도 시각이 그대로면 만날 곳은 바꿀 수 있다. 시작이 얼마 남지 않았으면 정했다는 메시지가 곧 알림이므로 또 알리지 않는다. */
        fun set(roomId: UUID, place: String, startsAt: Instant, repeat: Repeat?, zone: ZoneId, now: Instant, before: Appointment? = null, until: LocalDate? = null): Appointment {
            // PostgreSQL 은 NUL 문자를 저장하지 못한다
            val trimmed = place.replace("\u0000", "").trim()
            if (trimmed.isEmpty() || trimmed.length > PLACE_MAX_LENGTH) throw DomainValidationException("장소는 1~${PLACE_MAX_LENGTH}자여야 합니다.")
            if (startsAt <= now && startsAt != before?.startsAt) throw DomainValidationException("지난 시각으로 약속을 정할 수 없습니다.")
            if (startsAt > now + MAX_AHEAD) throw DomainValidationException("약속은 1년 안의 시각이어야 합니다.")
            // 때를 바꾸지 않았으면 처음 정한 사람의 시간대와 시각을 이어받는다. 다른 시간대의 사람이나 서머타임에 밀린 날에 장소만 바꿔도 다음 약속이 달라지지 않는다
            val kept = before?.takeIf { it.startsAt == startsAt }
            val (setZone, localTime) = kept?.let { it.zone to it.localTime } ?: (zone to startsAt.atZone(zone).toLocalTime())
            if (until != null) {
                if (repeat == null) throw DomainValidationException("끝나는 날은 되풀이하는 약속에만 정할 수 있습니다.")
                val firstDay = kept?.day ?: startsAt.atZone(setZone).toLocalDate()
                if (until < firstDay) throw DomainValidationException("끝나는 날은 약속 날보다 앞설 수 없습니다.")
                if (until > firstDay + MAX_REPEATING) throw DomainValidationException("끝나는 날은 1년 안이어야 합니다.")
            }
            return Appointment(roomId, trimmed, startsAt, nextReminder(startsAt, now), repeat, setZone, localTime, until, kept?.movedFrom)
                // 되풀이나 끝나는 날을 바꾸면 다음 것이 앞당겨질 수 있다
                .also { if (it.hidesNext(now)) throw DomainValidationException("옮겨 둔 이번 시각이 다음 약속과 너무 가깝습니다. 만날 시각도 새로 정해 주세요.") }
        }

        fun restore(roomId: UUID, place: String, startsAt: Instant, remindAt: Instant?, repeat: Repeat?, zone: ZoneId, localTime: LocalTime, until: LocalDate?, movedFrom: LocalDate?) = Appointment(roomId, place, startsAt, remindAt, repeat, zone, localTime, until, movedFrom)
    }
}
