package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Member

interface SignUpUseCase {
    fun signUp(command: SignUpCommand): Member
}
