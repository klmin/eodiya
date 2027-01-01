package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.SuspendedMember
import java.time.Instant
import java.util.UUID

interface SuspensionPort {
    /** 이미 있으면 그대로 둔다. */
    fun save(account: Account, suspendedAt: Instant)

    fun delete(account: Account)

    /** 이 회원의 계정이 막혔는지. */
    fun exists(memberId: UUID): Boolean

    /** 막힌 회원을 id 의 역순으로, before 보다 앞의 것부터. */
    fun findAll(before: UUID?, limit: Int): List<SuspendedMember>
}
