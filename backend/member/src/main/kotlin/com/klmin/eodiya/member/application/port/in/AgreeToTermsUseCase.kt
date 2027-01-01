package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.TermsAgreement
import java.util.UUID

interface AgreeToTermsUseCase {
    /** version 은 화면이 보여 준 판. 지금 판이 아니면 읽지 않은 글에 동의하는 것이라 거절한다. */
    fun agree(memberId: UUID, version: String)

    /** 동의한 판마다 그때. 오래된 것부터. */
    fun getAgreements(memberId: UUID): List<TermsAgreement>

    /** 지금 판의 약관에 동의했는지. */
    fun hasAgreed(memberId: UUID): Boolean
}
