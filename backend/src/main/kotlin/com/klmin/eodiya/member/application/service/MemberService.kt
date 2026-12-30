package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.id.newId
import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.member.application.port.`in`.AuthenticateUseCase
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.application.port.`in`.SignUpCommand
import com.klmin.eodiya.member.application.port.`in`.SignUpUseCase
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.PasswordHashPort
import com.klmin.eodiya.member.application.port.out.SaveMemberPort
import com.klmin.eodiya.member.domain.Member
import com.klmin.eodiya.member.domain.RawPassword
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
    private val passwordHashPort: PasswordHashPort,
    private val clock: Clock,
) : SignUpUseCase,
    AuthenticateUseCase,
    GetMembersUseCase {

    @Transactional
    override fun signUp(command: SignUpCommand): Member {
        val hash = passwordHashPort.hash(RawPassword(command.password).value)
        val member = Member.register(newId(), command.email, hash, command.nickname, clock.instant())
        if (!saveMemberPort.saveIfEmailUnused(member)) {
            throw ConflictException("이미 가입한 이메일입니다.")
        }
        log.info("member signed up: id={}", member.id)
        return member
    }

    override fun authenticate(email: String, password: String): Member? {
        val member = try {
            loadMemberPort.findByEmail(Member.normalizeEmail(email))
        } catch (_: DomainValidationException) {
            null
        }
        return member.takeIf { passwordHashPort.matches(password, it?.passwordHash) }
    }

    override fun getMember(id: UUID): Member = getMembers(listOf(id)).singleOrNull() ?: throw MemberNotFoundException()

    override fun getMembers(ids: Collection<UUID>): List<Member> = loadMemberPort.findByIds(ids)

    private companion object {
        private val log = LoggerFactory.getLogger(MemberService::class.java)
    }
}
