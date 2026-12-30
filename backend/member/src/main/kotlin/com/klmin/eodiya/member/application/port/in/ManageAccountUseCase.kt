package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface ManageAccountUseCase {
    fun rename(memberId: UUID, nickname: String): Member

    /** 개인정보를 지우고, 방에서도 나가게 알린다. 되돌릴 수 없어서 비밀번호를 다시 확인한다. */
    fun withdraw(command: WithdrawCommand)
}

data class WithdrawCommand(val memberId: UUID, val password: String) {
    override fun toString() = "WithdrawCommand(****)"
}
