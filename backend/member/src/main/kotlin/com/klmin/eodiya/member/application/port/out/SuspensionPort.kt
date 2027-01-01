package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Account
import java.time.Instant
import java.util.UUID

interface SuspensionPort {
    /** 이미 있으면 그대로 둔다. */
    fun save(account: Account, suspendedAt: Instant)

    fun delete(account: Account)

    /** 이 회원의 계정이 막혔는지. */
    fun exists(memberId: UUID): Boolean
}
