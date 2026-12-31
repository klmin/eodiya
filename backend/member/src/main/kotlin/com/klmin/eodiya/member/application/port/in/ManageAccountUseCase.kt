package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface ManageAccountUseCase {
    fun rename(memberId: UUID, nickname: String): Member

    /** 로그인한 채로 자리를 비운 사이 남이 바꾸지 못하게 지금 비밀번호를 확인한다. */
    fun changePassword(command: ChangePasswordCommand)

    /** 개인정보를 지우고, 방에서도 나가게 알린다. 되돌릴 수 없어서 비밀번호를 다시 확인한다. */
    fun withdraw(command: WithdrawCommand)
}

data class ChangePasswordCommand(val memberId: UUID, val currentPassword: String, val newPassword: String) {
    override fun toString() = "ChangePasswordCommand(****)"
}

data class WithdrawCommand(val memberId: UUID, val password: String) {
    override fun toString() = "WithdrawCommand(****)"
}
