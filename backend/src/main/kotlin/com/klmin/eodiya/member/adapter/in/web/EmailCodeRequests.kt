package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.member.application.port.`in`.ResetPasswordCommand
import com.klmin.eodiya.member.domain.EmailCodePurpose
import com.klmin.eodiya.member.domain.Member
import com.klmin.eodiya.member.domain.RawPassword
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

data class EmailCodeRequest(
    @field:NotBlank @field:Email @field:Size(max = Member.EMAIL_MAX_LENGTH)
    val email: String?,
    @field:NotNull
    val purpose: EmailCodePurpose?,
) {
    override fun toString() = "EmailCodeRequest(purpose=$purpose)"
}

data class ResetPasswordRequest(
    @field:NotBlank @field:Email @field:Size(max = Member.EMAIL_MAX_LENGTH)
    val email: String?,
    @field:NotBlank @field:Size(max = 6)
    val code: String?,
    @field:NotBlank @field:Size(min = RawPassword.MIN_LENGTH, max = RawPassword.MAX_BYTES)
    val newPassword: String?,
) {
    fun toCommand() = ResetPasswordCommand(email!!, code!!, newPassword!!)

    override fun toString() = "ResetPasswordRequest(****)"
}
