package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Member

interface ResetPasswordUseCase {
    fun resetPassword(command: ResetPasswordCommand): Member
}

data class ResetPasswordCommand(val email: String, val code: String, val newPassword: String) {
    override fun toString() = "ResetPasswordCommand(****)"
}
