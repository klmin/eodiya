package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.error.ForbiddenException
import com.klmin.eodiya.common.security.IdentityGate
import com.klmin.eodiya.member.application.port.`in`.AgreeToTermsUseCase
import org.springframework.stereotype.Component
import java.util.UUID

/** 약관에 동의하기 전에는 방, 대화, 위치를 쓸 수 없다. 로그아웃과 탈퇴는 신원이 필요 없어 할 수 있다. */
@Component
class TermsGate(private val agreeToTermsUseCase: AgreeToTermsUseCase) : IdentityGate {

    override fun check(memberId: UUID) {
        if (!agreeToTermsUseCase.hasAgreed(memberId)) throw ForbiddenException("약관에 동의해야 쓸 수 있습니다.")
    }
}
