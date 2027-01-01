package com.klmin.eodiya.appointment.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.io.Serializable
import java.util.UUID

@Entity
@Table(name = "appointment_answers")
internal class AppointmentAnswerJpaEntity(id: AppointmentAnswerId, going: Boolean) {

    @EmbeddedId
    var id: AppointmentAnswerId = id
        protected set

    @Column(nullable = false)
    var going: Boolean = going
        protected set
}

@Embeddable
internal data class AppointmentAnswerId(
    @Column(name = "room_id") val roomId: UUID,
    @Column(name = "member_id") val memberId: UUID,
) : Serializable
