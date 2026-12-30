package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.member.application.port.`in`.WithdrawCommand
import com.klmin.eodiya.member.domain.Member
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.util.UUID

data class RenameRequest(
    @field:NotBlank @field:Size(max = Member.NICKNAME_MAX_LENGTH)
    val nickname: String?,
)

data class WithdrawRequest(
    @field:NotBlank @field:Size(max = 200)
    val password: String?,
) {
    fun toCommand(memberId: UUID) = WithdrawCommand(memberId, password!!)

    override fun toString() = "WithdrawRequest(****)"
}
