package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.EmailCodePurpose

interface RequestEmailCodeUseCase {
    /** 가입한 이메일인지는 호출한 쪽에 알려 주지 않는다. 메일로만 알 수 있다. */
    fun requestCode(email: String, purpose: EmailCodePurpose)
}
