package com.klmin.eodiya.appointment.adapter.out.persistence

import com.klmin.eodiya.appointment.domain.Repeat
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@Entity
@Table(name = "appointments")
internal class AppointmentJpaEntity(roomId: UUID, place: String, startsAt: Instant, remindAt: Instant?, repeat: Repeat?, timeZone: String, localTime: LocalTime?, until: LocalDate?, movedFrom: LocalDate?) {

    @Id
    @Column(name = "room_id")
    var roomId: UUID = roomId
        protected set

    @Column(nullable = false, length = 50)
    var place: String = place
        protected set

    @Column(name = "starts_at", nullable = false)
    var startsAt: Instant = startsAt
        protected set

    @Column(name = "remind_at")
    var remindAt: Instant? = remindAt
        protected set

    @Enumerated(EnumType.STRING)
    @Column(name = "repeats", length = 10)
    var repeat: Repeat? = repeat
        protected set

    @Column(name = "time_zone", nullable = false, length = 64)
    var timeZone: String = timeZone
        protected set

    @Column(name = "local_time")
    var localTime: LocalTime? = localTime
        protected set

    @Column(name = "repeats_until")
    var until: LocalDate? = until
        protected set

    @Column(name = "moved_from")
    var movedFrom: LocalDate? = movedFrom
        protected set
}
