package com.klmin.eodiya.member.adapter.out.persistence

import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.SaveMemberPort
import com.klmin.eodiya.member.domain.Member
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class MemberPersistenceAdapter(
    private val repository: MemberJpaRepository,
) : LoadMemberPort,
    SaveMemberPort {

    override fun findByIds(ids: Collection<UUID>): List<Member> = repository.findAllById(ids).map { it.toDomain() }

    override fun findByEmail(email: String): Member? = repository.findByEmail(email)?.toDomain()

    override fun findActiveForUpdate(id: UUID): Member? = repository.findActiveForUpdate(id)?.toDomain()

    override fun findActiveForShare(id: UUID): Member? = repository.findActiveForShare(id)?.toDomain()

    // 조회 후 저장하면 동시에 온 같은 이메일을 놓친다. 유니크 제약에 맡기고 넣은 행이 있는지로 판단한다
    override fun saveIfEmailUnused(member: Member): Boolean = with(member) { repository.insertIfEmailUnused(id, email, passwordHash, nickname, createdAt) } == 1

    // 같은 트랜잭션에서 잠그고 읽은 엔티티가 1차 캐시에서 나온다
    override fun update(member: Member) {
        val entity = checkNotNull(repository.findByIdOrNull(member.id)) { "member not found: ${member.id}" }
        with(member) { entity.update(email, passwordHash, nickname, withdrawnAt) }
    }

    override fun updatePasswordHash(id: UUID, passwordHash: String) = repository.updatePasswordHash(id, passwordHash)

    private fun MemberJpaEntity.toDomain() = Member.restore(id, email, passwordHash, nickname, createdAt, withdrawnAt)
}
