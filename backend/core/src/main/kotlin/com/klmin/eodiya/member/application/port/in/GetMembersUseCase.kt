package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface GetMembersUseCase {
    fun getMember(id: UUID): Member

    /** 탈퇴하지 않은 회원인지 보고, 부른 쪽 트랜잭션이 끝날 때까지 탈퇴를 미룬다. 탈퇴했으면 MemberNotFoundException. */
    fun holdActive(id: UUID)

    /** 탈퇴한 회원도 나온다. */
    fun getMembers(ids: Collection<UUID>): List<Member>
}
