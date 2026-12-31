package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.SignInUseCase
import com.klmin.eodiya.member.domain.Account
import java.util.UUID

/** 로그인 서버에서 처음 온 회원을 만든다. */
class TestMembers(private val signInUseCase: SignInUseCase, private val fakeSso: FakeSso) {
    fun signUp(nickname: String = "민", subject: String = "${UUID.randomUUID()}"): UUID = signInUseCase.signIn(Account(fakeSso.issuer, subject), nickname).id
}
