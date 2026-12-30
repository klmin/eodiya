package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface ManageAccountUseCase {
    fun rename(memberId: UUID, nickname: String): Member

    /** 모든 방에서 나가고 개인정보를 지운다. 되돌릴 수 없어서 비밀번호를 다시 확인한다. */
    fun withdraw(command: WithdrawCommand)
}

data class WithdrawCommand(val memberId: UUID, val password: String) {
    override fun toString() = "WithdrawCommand(****)"
}
