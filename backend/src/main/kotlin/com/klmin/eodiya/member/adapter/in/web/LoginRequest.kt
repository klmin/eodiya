package com.klmin.eodiya.member.adapter.`in`.web

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class LoginRequest(
    @field:NotBlank @field:Size(max = 254)
    val email: String?,
    @field:NotBlank @field:Size(max = 200)
    val password: String?,
) {
    override fun toString() = "LoginRequest(****)"
}
