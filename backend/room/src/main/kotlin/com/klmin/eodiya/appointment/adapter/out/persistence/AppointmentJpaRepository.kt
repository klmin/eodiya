package com.klmin.eodiya.appointment.adapter.out.persistence

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface AppointmentJpaRepository : JpaRepository<AppointmentJpaEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AppointmentJpaEntity a where a.roomId = :roomId")
    fun findByRoomForUpdate(roomId: UUID): AppointmentJpaEntity?

    @Query(
        "select * from appointments where not reminded and starts_at <= :startsUntil order by starts_at limit 1 for update skip locked",
        nativeQuery = true,
    )
    fun findToRemindForUpdate(startsUntil: Instant): AppointmentJpaEntity?

    @Query(
        "select * from appointments where repeats is not null and starts_at <= :startsUntil order by starts_at limit 1 for update skip locked",
        nativeQuery = true,
    )
    fun findToRepeatForUpdate(startsUntil: Instant): AppointmentJpaEntity?

    @Modifying
    @Query("delete from AppointmentJpaEntity a where a.roomId = :roomId")
    fun deleteByRoom(roomId: UUID)

    @Modifying
    @Query("delete from AppointmentJpaEntity a where a.repeat is null and a.startsAt <= :startsUntil")
    fun deleteOnceStartedUntil(startsUntil: Instant)
}
