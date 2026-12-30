package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface GetMembersUseCase {
    fun getMember(id: UUID): Member

    fun getMembers(ids: Collection<UUID>): List<Member>
}
