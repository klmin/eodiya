package com.klmin.eodiya.member.adapter.out.persistence

import com.klmin.eodiya.common.jooq.tables.references.MEMBERS
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.SaveMemberPort
import com.klmin.eodiya.member.domain.Member
import org.jooq.DSLContext
import org.springframework.stereotype.Component
import java.time.ZoneOffset
import java.util.UUID

@Component
internal class MemberPersistenceAdapter(
    private val repository: MemberJpaRepository,
    private val dsl: DSLContext,
) : LoadMemberPort,
    SaveMemberPort {

    override fun findByIds(ids: Collection<UUID>): List<Member> = repository.findAllById(ids).map { it.toDomain() }

    override fun findByEmail(email: String): Member? = repository.findByEmail(email)?.toDomain()

    // 조회 후 저장하면 동시에 온 같은 이메일을 놓친다. 유니크 제약에 맡기고 넣은 행이 있는지로 판단한다
    override fun saveIfEmailUnused(member: Member): Boolean = dsl.insertInto(MEMBERS)
        .set(MEMBERS.ID, member.id)
        .set(MEMBERS.EMAIL, member.email)
        .set(MEMBERS.PASSWORD_HASH, member.passwordHash)
        .set(MEMBERS.NICKNAME, member.nickname)
        .set(MEMBERS.CREATED_AT, member.createdAt.atOffset(ZoneOffset.UTC))
        .onConflict(MEMBERS.EMAIL).doNothing()
        .execute() == 1

    private fun MemberJpaEntity.toDomain() = Member.restore(id, email, passwordHash, nickname, createdAt)
}
