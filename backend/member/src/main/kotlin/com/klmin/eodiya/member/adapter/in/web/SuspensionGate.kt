package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.security.IdentityGate
import com.klmin.eodiya.member.application.MemberSuspendedException
import com.klmin.eodiya.member.application.port.`in`.SuspendMemberUseCase
import org.springframework.stereotype.Component
import java.util.UUID

/** 운영자가 막은 회원은 방, 대화, 위치를 쓸 수 없다. 로그인, 로그아웃, 탈퇴는 할 수 있다. */
@Component
class SuspensionGate(private val suspendMemberUseCase: SuspendMemberUseCase) : IdentityGate {

    override fun check(memberId: UUID) {
        if (suspendMemberUseCase.isSuspended(memberId)) throw MemberSuspendedException()
    }
}
