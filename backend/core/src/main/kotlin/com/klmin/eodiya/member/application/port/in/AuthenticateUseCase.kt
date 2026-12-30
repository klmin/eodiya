package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Member

interface AuthenticateUseCase {
    /** 이메일이나 비밀번호가 틀리면 null. 어느 쪽이 틀렸는지는 알려 주지 않는다. */
    fun authenticate(email: String, password: String): Member?
}
