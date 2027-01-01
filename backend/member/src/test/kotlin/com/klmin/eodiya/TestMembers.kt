package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.AgreeToTermsUseCase
import com.klmin.eodiya.member.application.port.`in`.SignInUseCase
import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.Terms
import java.util.UUID

/** 로그인 서버에서 처음 와서 약관에 동의한 회원을 만든다. */
class TestMembers(private val signInUseCase: SignInUseCase, private val agreeToTermsUseCase: AgreeToTermsUseCase, private val fakeSso: FakeSso) {
    fun signUp(nickname: String = "민", subject: String = "${UUID.randomUUID()}"): UUID = signInUseCase.signIn(Account(fakeSso.issuer, subject), nickname).id
        .also { agreeToTermsUseCase.agree(it, Terms.VERSION) }
}
