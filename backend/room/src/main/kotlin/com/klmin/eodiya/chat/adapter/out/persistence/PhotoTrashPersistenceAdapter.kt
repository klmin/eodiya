package com.klmin.eodiya.chat.adapter.out.persistence

import com.klmin.eodiya.chat.application.port.out.PhotoTrashPort
import com.klmin.eodiya.common.jooq.tables.references.CHAT_MESSAGES
import com.klmin.eodiya.common.jooq.tables.references.PHOTO_TRASH
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Component
internal class PhotoTrashPersistenceAdapter(private val dsl: DSLContext) : PhotoTrashPort {

    override fun put(photoId: UUID, deleteAfter: Instant) {
        with(PHOTO_TRASH) { dsl.insertInto(this, PHOTO_ID, DELETE_AFTER).values(photoId, deleteAfter.toUtc()).execute() }
    }

    override fun putAllOf(roomId: UUID, deleteAfter: Instant) {
        with(PHOTO_TRASH) {
            dsl.insertInto(this, PHOTO_ID, DELETE_AFTER)
                .select(
                    dsl.select(CHAT_MESSAGES.PHOTO_ID, DSL.`val`(deleteAfter.toUtc())).from(CHAT_MESSAGES)
                        .where(CHAT_MESSAGES.ROOM_ID.eq(roomId), CHAT_MESSAGES.PHOTO_ID.isNotNull),
                )
                .execute()
        }
    }

    override fun remove(photoId: UUID): Boolean = with(PHOTO_TRASH) { dsl.deleteFrom(this).where(PHOTO_ID.eq(photoId)).execute() > 0 }

    override fun findNextForUpdate(now: Instant): UUID? = with(PHOTO_TRASH) {
        dsl.select(PHOTO_ID).from(this).where(DELETE_AFTER.le(now.toUtc())).orderBy(DELETE_AFTER).limit(1).forUpdate().skipLocked().fetchOne(PHOTO_ID)
    }

    private fun Instant.toUtc(): OffsetDateTime = atOffset(ZoneOffset.UTC)
}
