package com.klmin.eodiya.member.application.port.out

import java.time.Instant
import java.util.UUID

interface TermsAgreementPort {
    /** 이미 동의한 판이면 처음 동의한 때를 그대로 둔다. */
    fun save(memberId: UUID, version: String, agreedAt: Instant)

    fun exists(memberId: UUID, version: String): Boolean
}
