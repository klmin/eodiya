package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.member.application.port.`in`.ChangePasswordCommand
import com.klmin.eodiya.member.application.port.`in`.WithdrawCommand
import com.klmin.eodiya.member.domain.Member
import com.klmin.eodiya.member.domain.RawPassword
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.util.UUID

data class RenameRequest(
    @field:NotBlank @field:Size(max = Member.NICKNAME_MAX_LENGTH)
    val nickname: String?,
)

data class ChangePasswordRequest(
    @field:NotBlank @field:Size(max = 200)
    val currentPassword: String?,
    @field:NotBlank @field:Size(min = RawPassword.MIN_LENGTH, max = RawPassword.MAX_BYTES)
    val newPassword: String?,
) {
    fun toCommand(memberId: UUID) = ChangePasswordCommand(memberId, currentPassword!!, newPassword!!)

    override fun toString() = "ChangePasswordRequest(****)"
}

data class WithdrawRequest(
    @field:NotBlank @field:Size(max = 200)
    val password: String?,
) {
    fun toCommand(memberId: UUID) = WithdrawCommand(memberId, password!!)

    override fun toString() = "WithdrawRequest(****)"
}
