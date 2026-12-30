package com.klmin.eodiya.member.adapter.out.persistence

import com.klmin.eodiya.common.jooq.tables.references.MEMBERS
import com.klmin.eodiya.member.application.port.out.MemberCopyPort
import com.klmin.eodiya.member.domain.MemberCopy
import org.jooq.DSLContext
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class MemberCopyPersistenceAdapter(private val dsl: DSLContext) : MemberCopyPort {

    override fun save(id: UUID, nickname: String) {
        with(MEMBERS) {
            dsl.insertInto(this).set(ID, id).set(NICKNAME, nickname)
                .onConflict(ID).doUpdate().set(NICKNAME, nickname).where(WITHDRAWN.isFalse)
                .execute()
        }
    }

    override fun saveIfAbsent(id: UUID, nickname: String) {
        with(MEMBERS) { dsl.insertInto(this).set(ID, id).set(NICKNAME, nickname).onConflict(ID).doNothing().execute() }
    }

    override fun saveWithdrawn(id: UUID) {
        with(MEMBERS) {
            dsl.insertInto(this).set(ID, id).set(NICKNAME, MemberCopy.WITHDRAWN_NICKNAME).set(WITHDRAWN, true)
                .onConflict(ID).doUpdate().set(NICKNAME, MemberCopy.WITHDRAWN_NICKNAME).set(WITHDRAWN, true)
                .execute()
        }
    }

    override fun findForShare(id: UUID): MemberCopy? = with(MEMBERS) {
        dsl.selectFrom(this).where(ID.eq(id)).forShare().fetchOne { MemberCopy(it[ID]!!, it[NICKNAME]!!, it[WITHDRAWN]!!) }
    }

    override fun findNicknames(ids: Collection<UUID>): Map<UUID, String> = with(MEMBERS) {
        dsl.select(ID, NICKNAME).from(this).where(ID.`in`(ids)).associate { it[ID]!! to it[NICKNAME]!! }
    }
}
