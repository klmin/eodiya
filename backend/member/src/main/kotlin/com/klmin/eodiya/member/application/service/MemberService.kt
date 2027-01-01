package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.common.id.newId
import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.member.application.MemberSuspendedException
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.application.port.`in`.ManageAccountUseCase
import com.klmin.eodiya.member.application.port.`in`.SignInUseCase
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.PublishMemberEventPort
import com.klmin.eodiya.member.application.port.out.SaveMemberPort
import com.klmin.eodiya.member.application.port.out.SuspensionPort
import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.Member
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
@Transactional(readOnly = true)
class MemberService(
    private val loadMemberPort: LoadMemberPort,
    private val saveMemberPort: SaveMemberPort,
    private val suspensionPort: SuspensionPort,
    private val events: PublishMemberEventPort,
    private val clock: Clock,
) : SignInUseCase,
    ManageAccountUseCase,
    GetMembersUseCase {

    @Transactional
    override fun signIn(account: Account, nickname: String?): Member = loadMemberPort.findByAccount(account) ?: join(account, nickname)

    private fun join(account: Account, nickname: String?): Member {
        val member = Member.join(newId(), account, nickname, clock.instant())
        // 두 기기에서 동시에 처음 로그인했으면 먼저 만든 쪽을 쓴다
        if (!saveMemberPort.saveIfAccountUnused(member)) return checkNotNull(loadMemberPort.findByAccount(account)) { "member vanished" }
        events.saved(member)
        log.info("member joined: id={}", member.id)
        return member
    }

    @Transactional
    override fun rename(memberId: UUID, nickname: String): Member {
        val member = activeForUpdate(memberId)
        // 닉네임은 방에 그대로 보인다. 막힌 뒤에 이름으로 말을 걸지 못하게 한다
        if (suspensionPort.exists(memberId)) throw MemberSuspendedException()
        return member.rename(nickname).also {
            saveMemberPort.update(it)
            events.saved(it)
        }
    }

    @Transactional
    override fun withdraw(memberId: UUID) {
        saveMemberPort.update(activeForUpdate(memberId).withdraw(clock.instant()))
        events.withdrawn(memberId)
        log.info("member withdrawn: id={}", memberId)
    }

    private fun activeForUpdate(id: UUID) = loadMemberPort.findActiveForUpdate(id) ?: throw MemberNotFoundException()

    override fun getMember(id: UUID): Member = loadMemberPort.findById(id) ?: throw MemberNotFoundException()

    override fun findByAccount(account: Account): Member? = loadMemberPort.findByAccount(account)

    private companion object {
        private val log = LoggerFactory.getLogger(MemberService::class.java)
    }
}
