package com.klmin.eodiya.member.application.port.`in`

data class SignUpCommand(val email: String, val password: String, val nickname: String, val code: String) {
    override fun toString() = "SignUpCommand(****)"
}
