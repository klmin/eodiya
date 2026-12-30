package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.member.application.port.`in`.SignUpCommand
import com.klmin.eodiya.member.domain.Member
import com.klmin.eodiya.member.domain.RawPassword
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class SignUpRequest(
    @field:NotBlank @field:Email @field:Size(max = Member.EMAIL_MAX_LENGTH)
    val email: String?,
    @field:NotBlank @field:Size(min = RawPassword.MIN_LENGTH, max = RawPassword.MAX_BYTES)
    val password: String?,
    @field:NotBlank @field:Size(max = Member.NICKNAME_MAX_LENGTH)
    val nickname: String?,
    @field:NotBlank @field:Size(max = 6)
    val code: String?,
) {
    fun toCommand() = SignUpCommand(email!!, password!!, nickname!!, code!!)

    override fun toString() = "SignUpRequest(****)"
}
