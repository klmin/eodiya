package com.klmin.eodiya.appointment.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 방에서 만나기로 한 곳과 때. 불변이고, 방마다 하나다. 생성은 set(새로 정함) / restore(저장된 것) 로만 한다.
 *
 * 위치 공유와는 별개다. 시간이 되어도 공유를 켜지 않고, 켤지 묻기만 한다 (ADR 0001, 0015).
 */
class Appointment private constructor(val roomId: UUID, val place: String, val startsAt: Instant, val reminded: Boolean) {

    fun isSameAs(other: Appointment): Boolean = place == other.place && startsAt == other.startsAt

    /** 지난 약속은 어디에 있었는지의 기록이 되므로 보여 주지도, 남기지도 않는다. */
    fun isOver(now: Instant): Boolean = startsAt + KEPT_AFTER_START <= now

    fun hasStarted(now: Instant): Boolean = startsAt <= now

    /** 방에 남길 말. 시각은 정한 사람의 시간대로 쓴다. */
    fun describe(zone: ZoneId): String = "${TIME.withZone(zone).format(startsAt)}, $place"

    fun remind() = Appointment(roomId, place, startsAt, reminded = true)

    companion object {
        const val PLACE_MAX_LENGTH = 50
        val REMIND_BEFORE: Duration = Duration.ofMinutes(30)
        val KEPT_AFTER_START: Duration = Duration.ofHours(3)
        private val TIME = DateTimeFormatter.ofPattern("M월 d일 (E) a h:mm", Locale.KOREAN)
        private val MAX_AHEAD: Duration = Duration.ofDays(365)

        /** 이미 시작했어도 시각이 그대로면 만날 곳은 바꿀 수 있다. 시작이 얼마 남지 않았으면 정했다는 메시지가 곧 알림이므로 또 알리지 않는다. */
        fun set(roomId: UUID, place: String, startsAt: Instant, now: Instant, before: Appointment? = null): Appointment {
            // PostgreSQL 은 NUL 문자를 저장하지 못한다
            val trimmed = place.replace("\u0000", "").trim()
            if (trimmed.isEmpty() || trimmed.length > PLACE_MAX_LENGTH) throw DomainValidationException("장소는 1~${PLACE_MAX_LENGTH}자여야 합니다.")
            if (startsAt <= now && startsAt != before?.startsAt) throw DomainValidationException("지난 시각으로 약속을 정할 수 없습니다.")
            if (startsAt > now + MAX_AHEAD) throw DomainValidationException("약속은 1년 안의 시각이어야 합니다.")
            return Appointment(roomId, trimmed, startsAt, reminded = startsAt - REMIND_BEFORE <= now)
        }

        fun restore(roomId: UUID, place: String, startsAt: Instant, reminded: Boolean) = Appointment(roomId, place, startsAt, reminded)
    }
}
