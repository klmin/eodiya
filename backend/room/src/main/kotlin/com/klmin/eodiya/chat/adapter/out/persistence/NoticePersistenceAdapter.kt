package com.klmin.eodiya.chat.adapter.out.persistence

import com.klmin.eodiya.chat.application.port.out.NoticePort
import com.klmin.eodiya.common.jooq.tables.references.ROOM_NOTICES
import org.jooq.DSLContext
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class NoticePersistenceAdapter(private val dsl: DSLContext) : NoticePort {

    override fun find(roomId: UUID): Long? = with(ROOM_NOTICES) {
        dsl.select(SEQ).from(this).where(ROOM_ID.eq(roomId)).fetchOne(SEQ)
    }

    override fun save(roomId: UUID, seq: Long) {
        with(ROOM_NOTICES) { dsl.insertInto(this).set(ROOM_ID, roomId).set(SEQ, seq).onConflict(ROOM_ID).doUpdate().set(SEQ, seq).execute() }
    }

    override fun delete(roomId: UUID, seq: Long): Boolean = with(ROOM_NOTICES) {
        dsl.deleteFrom(this).where(ROOM_ID.eq(roomId), SEQ.eq(seq)).execute() > 0
    }
}
