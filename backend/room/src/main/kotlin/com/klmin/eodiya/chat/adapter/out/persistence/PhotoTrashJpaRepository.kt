package com.klmin.eodiya.chat.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface PhotoTrashJpaRepository : JpaRepository<PhotoTrashJpaEntity, UUID> {
    @Modifying
    @Query(
        """
        insert into PhotoTrashJpaEntity (photoId, deleteAfter)
        select m.photoId, cast(:deleteAfter as Instant) from ChatMessageJpaEntity m where m.roomId = :roomId and m.photoId is not null
        """,
    )
    fun insertAllOf(roomId: UUID, deleteAfter: Instant)

    @Modifying
    @Query("delete from PhotoTrashJpaEntity p where p.photoId = :photoId")
    fun deleteExactly(photoId: UUID): Int
}
