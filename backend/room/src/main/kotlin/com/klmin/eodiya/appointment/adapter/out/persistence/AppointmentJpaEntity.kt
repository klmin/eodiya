package com.klmin.eodiya.appointment.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "appointments")
internal class AppointmentJpaEntity(roomId: UUID, place: String, startsAt: Instant, reminded: Boolean) {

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

    @Column(nullable = false)
    var reminded: Boolean = reminded
        protected set
}
