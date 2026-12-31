package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface LoadMemberPort {
    fun findById(id: UUID): Member?

    fun findByAccount(account: Account): Member?

    /** 바꾸기 위해 읽는다. 탈퇴했으면 null. */
    fun findActiveForUpdate(id: UUID): Member?
}
