package com.klmin.eodiya.member.adapter.out.persistence

import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.SaveMemberPort
import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.Member
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class MemberPersistenceAdapter(
    private val repository: MemberJpaRepository,
) : LoadMemberPort,
    SaveMemberPort {

    override fun findById(id: UUID): Member? = repository.findByIdOrNull(id)?.toDomain()

    override fun findByAccount(account: Account): Member? = repository.findByIssuerAndSubject(account.issuer, account.subject)?.toDomain()

    override fun findActiveForUpdate(id: UUID): Member? = repository.findActiveForUpdate(id)?.toDomain()

    // 조회 후 저장하면 동시에 온 같은 계정을 놓친다. 유니크 제약에 맡기고 넣은 행이 있는지로 판단한다
    override fun saveIfAccountUnused(member: Member): Boolean {
        val account = checkNotNull(member.account) { "no account: ${member.id}" }
        return repository.insertIfAccountUnused(member.id, account.issuer, account.subject, member.nickname, member.createdAt) == 1
    }

    // 같은 트랜잭션에서 잠그고 읽은 엔티티가 1차 캐시에서 나온다
    override fun update(member: Member) {
        val entity = checkNotNull(repository.findByIdOrNull(member.id)) { "member not found: ${member.id}" }
        with(member) { entity.update(account?.issuer, account?.subject, nickname, withdrawnAt) }
    }

    private fun MemberJpaEntity.toDomain() = Member.restore(id, issuer?.let { Account(it, subject!!) }, nickname, createdAt, withdrawnAt)
}
