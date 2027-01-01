package com.klmin.eodiya.member.application.port.`in`

import java.util.UUID

interface AgreeToTermsUseCase {
    /** version 은 화면이 보여 준 판. 지금 판이 아니면 읽지 않은 글에 동의하는 것이라 거절한다. */
    fun agree(memberId: UUID, version: String)

    /** 지금 판의 약관에 동의했는지. */
    fun hasAgreed(memberId: UUID): Boolean
}
