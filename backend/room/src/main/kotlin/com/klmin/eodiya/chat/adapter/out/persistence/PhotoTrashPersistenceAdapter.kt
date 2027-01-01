package com.klmin.eodiya.chat.adapter.out.persistence

import com.klmin.eodiya.chat.application.port.out.PhotoTrashPort
import com.klmin.eodiya.common.jooq.tables.references.PHOTO_TRASH
import org.jooq.DSLContext
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@Component
internal class PhotoTrashPersistenceAdapter(private val repository: PhotoTrashJpaRepository, private val dsl: DSLContext) : PhotoTrashPort {

    // 사진을 올리기 전에는 트랜잭션 밖에서 불러 바로 확정한다. 변경 쿼리와 달리 save 는 없으면 스스로 트랜잭션을 연다
    override fun put(photoId: UUID, deleteAfter: Instant) {
        repository.save(PhotoTrashJpaEntity(photoId, deleteAfter))
    }

    override fun putAllOf(roomId: UUID, deleteAfter: Instant) = repository.insertAllOf(roomId, deleteAfter)

    override fun remove(photoId: UUID): Boolean = repository.deleteExactly(photoId) > 0

    override fun findNextForUpdate(now: Instant): UUID? = with(PHOTO_TRASH) {
        dsl.select(PHOTO_ID).from(this).where(DELETE_AFTER.le(now.atOffset(ZoneOffset.UTC))).orderBy(DELETE_AFTER).limit(1).forUpdate().skipLocked().fetchOne(PHOTO_ID)
    }
}
