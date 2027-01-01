package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.TermsAgreement
import java.time.Instant
import java.util.UUID

interface TermsAgreementPort {
    /** 이미 동의한 판이면 처음 동의한 때를 그대로 둔다. */
    fun save(memberId: UUID, version: String, agreedAt: Instant)

    /** 동의한 판마다 그때. 오래된 것부터. */
    fun findAll(memberId: UUID): List<TermsAgreement>

    fun exists(memberId: UUID, version: String): Boolean
}
