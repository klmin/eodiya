package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.member.application.port.`in`.FollowMembersUseCase
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.application.port.out.AskMemberPort
import com.klmin.eodiya.member.application.port.out.MemberCopyPort
import com.klmin.eodiya.member.domain.MemberCopy
import com.klmin.eodiya.member.domain.MemberWithdrawn
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class MemberCopyService(
    private val memberCopyPort: MemberCopyPort,
    private val askMemberPort: AskMemberPort,
    private val events: ApplicationEventPublisher,
) : GetMembersUseCase,
    FollowMembersUseCase {

    @Transactional(propagation = Propagation.MANDATORY)
    override fun holdActive(id: UUID) {
        val member = memberCopyPort.findForShare(id) ?: copy(id)
        if (member.withdrawn) throw MemberNotFoundException()
    }

    // 가입하자마자 방을 만들면 가입 이벤트보다 먼저 온다. 그때 한 번만 묻는다
    private fun copy(id: UUID): MemberCopy {
        val nickname = askMemberPort.findNickname(id) ?: throw MemberNotFoundException()
        memberCopyPort.saveIfAbsent(id, nickname)
        return checkNotNull(memberCopyPort.findForShare(id))
    }

    override fun getNickname(id: UUID): String = getNicknames(listOf(id))[id] ?: throw MemberNotFoundException()

    override fun getNicknames(ids: Collection<UUID>): Map<UUID, String> = memberCopyPort.findNicknames(ids)

    @Transactional
    override fun saved(id: UUID, nickname: String) = memberCopyPort.save(id, nickname)

    // 먼저 잠가서, 이 뒤로는 이 회원이 새 방에 들어가거나 방을 만들지 못한다 (holdActive)
    @Transactional
    override fun withdrawn(id: UUID) {
        memberCopyPort.saveWithdrawn(id)
        events.publishEvent(MemberWithdrawn(id))
    }
}
