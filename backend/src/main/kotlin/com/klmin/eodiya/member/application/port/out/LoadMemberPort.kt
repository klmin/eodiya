package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface LoadMemberPort {
    fun findByIds(ids: Collection<UUID>): List<Member>

    fun findByEmail(email: String): Member?

    /** 바꾸기 위해 읽는다. 탈퇴했으면 null. */
    fun findActiveForUpdate(id: UUID): Member?

    /** 트랜잭션이 끝날 때까지 바뀌지 않게 하고 읽는다. 탈퇴했으면 null. */
    fun findActiveForShare(id: UUID): Member?
}
