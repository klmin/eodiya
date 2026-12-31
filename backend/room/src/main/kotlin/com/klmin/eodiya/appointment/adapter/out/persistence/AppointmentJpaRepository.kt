package com.klmin.eodiya.appointment.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface AppointmentJpaRepository : JpaRepository<AppointmentJpaEntity, UUID> {

    @Query(
        "select * from appointments where not reminded and starts_at <= :startsUntil order by starts_at limit 1 for update skip locked",
        nativeQuery = true,
    )
    fun findToRemindForUpdate(startsUntil: Instant): AppointmentJpaEntity?

    @Modifying
    @Query("delete from AppointmentJpaEntity a where a.roomId = :roomId")
    fun deleteByRoom(roomId: UUID)

    @Modifying
    @Query("delete from AppointmentJpaEntity a where a.startsAt <= :startsUntil")
    fun deleteStartedUntil(startsUntil: Instant)
}
