package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface GetMembersUseCase {
    /** 탈퇴한 회원도 나온다. */
    fun getMember(id: UUID): Member

    fun findByAccount(account: Account): Member?
}
