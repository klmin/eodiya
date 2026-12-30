package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.FollowMembersUseCase
import java.util.UUID

/** member 서비스에서 가입한 회원. 가입 이벤트를 이미 받은 것으로 한다. */
class TestMembers(private val followMembersUseCase: FollowMembersUseCase) {
    fun signUp(nickname: String = "민"): UUID = UUID.randomUUID().also { followMembersUseCase.saved(it, nickname) }

    fun withdraw(memberId: UUID) = followMembersUseCase.withdrawn(memberId)
}
