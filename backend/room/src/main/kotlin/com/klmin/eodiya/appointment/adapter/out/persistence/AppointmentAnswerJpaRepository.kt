package com.klmin.eodiya.appointment.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

internal interface AppointmentAnswerJpaRepository : JpaRepository<AppointmentAnswerJpaEntity, AppointmentAnswerId> {
    @Modifying
    @Query(
        """
        insert into AppointmentAnswerJpaEntity as a (id.roomId, id.memberId, going) values (:roomId, :memberId, :going)
        on conflict (id.roomId, id.memberId) do update set going = excluded.going where a.going <> excluded.going
        """,
    )
    fun saveIfChanged(roomId: UUID, memberId: UUID, going: Boolean): Int

    @Modifying
    @Query("delete from AppointmentAnswerJpaEntity a where a.id.roomId = :roomId")
    fun deleteByRoom(roomId: UUID)
}
