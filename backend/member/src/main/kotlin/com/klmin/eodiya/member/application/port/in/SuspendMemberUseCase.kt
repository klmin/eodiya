package com.klmin.eodiya.member.application.port.`in`

import java.util.UUID

/** 운영자가 이용을 막고 푼다. 탈퇴했거나 없는 회원이면 MemberNotFoundException. */
interface SuspendMemberUseCase {
    /** 회원의 계정을 막는다. 탈퇴하고 다시 가입해도 막혀 있다. 이미 막았으면 그대로다. 열린 로그인은 부르는 쪽이 닫는다. */
    fun suspend(memberId: UUID)

    fun lift(memberId: UUID)

    fun isSuspended(memberId: UUID): Boolean
}
