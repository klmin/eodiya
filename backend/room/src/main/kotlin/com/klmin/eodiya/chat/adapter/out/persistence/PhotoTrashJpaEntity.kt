package com.klmin.eodiya.chat.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "photo_trash")
internal class PhotoTrashJpaEntity(photoId: UUID, deleteAfter: Instant) {

    @Id
    @Column(name = "photo_id")
    var photoId: UUID = photoId
        protected set

    @Column(name = "delete_after", nullable = false)
    var deleteAfter: Instant = deleteAfter
        protected set
}
