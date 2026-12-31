package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.Member

interface SignInUseCase {
    /** 로그인 서버가 확인한 계정의 회원. 처음이면 만든다. nickname 은 만들 때만 쓴다. */
    fun signIn(account: Account, nickname: String?): Member
}
