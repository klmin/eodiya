package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.member.application.port.`in`.AgreeToTermsUseCase
import com.klmin.eodiya.member.application.port.out.TermsAgreementPort
import com.klmin.eodiya.member.domain.Terms
import com.klmin.eodiya.member.domain.TermsAgreement
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
@Transactional(readOnly = true)
class TermsService(private val termsAgreementPort: TermsAgreementPort, private val clock: Clock) : AgreeToTermsUseCase {

    @Transactional
    override fun agree(memberId: UUID, version: String) {
        if (version != Terms.VERSION) throw ConflictException("약관이 바뀌었어요. 화면을 새로고침한 뒤 다시 읽어 주세요.")
        termsAgreementPort.save(memberId, version, clock.instant())
    }

    override fun getAgreements(memberId: UUID): List<TermsAgreement> = termsAgreementPort.findAll(memberId)

    override fun hasAgreed(memberId: UUID): Boolean = termsAgreementPort.exists(memberId, Terms.VERSION)
}
