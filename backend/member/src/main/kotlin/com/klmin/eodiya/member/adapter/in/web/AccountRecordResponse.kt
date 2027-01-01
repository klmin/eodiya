package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.member.domain.Member
import com.klmin.eodiya.member.domain.TermsAgreement
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import java.time.Instant

data class AccountRecordResponse(
    @field:Schema(requiredMode = REQUIRED, description = "로그인 서버의 계정 번호") val account: String,
    @field:Schema(requiredMode = REQUIRED) val joinedAt: Instant,
    @field:Schema(requiredMode = REQUIRED) val agreements: List<TermsAgreementResponse>,
) {
    override fun toString() = "AccountRecordResponse(****)"

    companion object {
        // 로그인한 회원이라 계정이 있다
        fun from(member: Member, agreements: List<TermsAgreement>) = AccountRecordResponse(member.account!!.subject, member.createdAt, agreements.map { TermsAgreementResponse(it.version, it.agreedAt) })
    }
}

data class TermsAgreementResponse(
    @field:Schema(requiredMode = REQUIRED) val version: String,
    @field:Schema(requiredMode = REQUIRED) val agreedAt: Instant,
)
