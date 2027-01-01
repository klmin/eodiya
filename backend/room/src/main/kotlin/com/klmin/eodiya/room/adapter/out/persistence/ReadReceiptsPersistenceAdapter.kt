package com.klmin.eodiya.room.adapter.out.persistence

import com.klmin.eodiya.common.jooq.tables.references.READ_RECEIPTS_OFF
import com.klmin.eodiya.room.application.port.out.ReadReceiptsPort
import org.jooq.DSLContext
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class ReadReceiptsPersistenceAdapter(private val repository: ReadReceiptsOffJpaRepository, private val dsl: DSLContext) : ReadReceiptsPort {

    override fun findOffAmong(memberIds: Collection<UUID>): Set<UUID> = with(READ_RECEIPTS_OFF) {
        dsl.select(MEMBER_ID).from(this).where(MEMBER_ID.`in`(memberIds)).fetchSet { it[MEMBER_ID]!! }
    }

    override fun turnOff(memberId: UUID): Boolean = repository.insertIfAbsent(memberId) > 0

    override fun turnOn(memberId: UUID): Boolean = repository.deleteExactly(memberId) > 0
}
