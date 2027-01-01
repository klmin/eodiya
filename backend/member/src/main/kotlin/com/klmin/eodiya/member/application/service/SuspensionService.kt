package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.member.application.port.`in`.SuspendMemberUseCase
import com.klmin.eodiya.member.application.port.`in`.SuspendedListResult
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.SuspensionPort
import com.klmin.eodiya.member.domain.Account
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
@Transactional(readOnly = true)
class SuspensionService(
    private val loadMemberPort: LoadMemberPort,
    private val suspensionPort: SuspensionPort,
    private val clock: Clock,
) : SuspendMemberUseCase {

    @Transactional
    override fun suspend(memberId: UUID) {
        suspensionPort.save(accountOf(memberId), clock.instant())
        log.info("member suspended: id={}", memberId)
    }

    @Transactional
    override fun lift(memberId: UUID) {
        suspensionPort.delete(accountOf(memberId))
        log.info("member suspension lifted: id={}", memberId)
    }

    override fun isSuspended(memberId: UUID): Boolean = suspensionPort.exists(memberId)

    override fun listSuspended(cursor: UUID?, size: Int): SuspendedListResult {
        // 한 명 더 읽어서 다음 페이지가 있는지 본다
        val found = suspensionPort.findAll(cursor, size + 1)
        val page = found.take(size)
        return SuspendedListResult(page, page.lastOrNull()?.memberId?.takeIf { found.size > size })
    }

    // 겹친 탈퇴가 끝나기를 기다린다. 탈퇴하면 어느 계정이었는지 알 수 없다
    private fun accountOf(memberId: UUID): Account = loadMemberPort.findActiveForUpdate(memberId)?.account ?: throw MemberNotFoundException()

    private companion object {
        private val log = LoggerFactory.getLogger(SuspensionService::class.java)
    }
}
