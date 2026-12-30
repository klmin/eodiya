package com.klmin.eodiya.member.application.port.`in`

import java.util.UUID

interface GetMembersUseCase {
    /** 탈퇴하지 않은 회원인지 보고, 부른 쪽 트랜잭션이 끝날 때까지 탈퇴 처리를 미룬다. 탈퇴했으면 MemberNotFoundException. */
    fun holdActive(id: UUID)

    fun getNickname(id: UUID): String

    /** 탈퇴한 회원도 나온다. 방에 들어온 적이 있으면 반드시 있다. */
    fun getNicknames(ids: Collection<UUID>): Map<UUID, String>
}
