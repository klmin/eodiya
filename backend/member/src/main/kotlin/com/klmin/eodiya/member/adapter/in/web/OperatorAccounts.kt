package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.security.Operators
import com.klmin.eodiya.common.security.SsoProperties
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.util.UUID

/** 회원이 아니라 계정으로 정한다. 회원 번호는 탈퇴하고 다시 가입하면 바뀐다. */
@Component
class OperatorAccounts(
    private val getMembersUseCase: GetMembersUseCase,
    private val sso: SsoProperties,
    @Value("\${eodiya.operator-accounts}") private val accounts: Set<String>,
) : Operators {

    override fun contains(memberId: UUID): Boolean = accounts.isNotEmpty() && getMembersUseCase.getMember(memberId).account.let { it?.issuer == sso.issuer && it.subject in accounts }
}
