package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface LoadMemberPort {
    fun findByIds(ids: Collection<UUID>): List<Member>

    fun findByEmail(email: String): Member?
}
