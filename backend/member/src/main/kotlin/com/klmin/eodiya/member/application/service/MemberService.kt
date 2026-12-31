package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.id.newId
import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.member.application.port.`in`.AuthenticateUseCase
import com.klmin.eodiya.member.application.port.`in`.ChangePasswordCommand
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.application.port.`in`.ManageAccountUseCase
import com.klmin.eodiya.member.application.port.`in`.ResetPasswordCommand
import com.klmin.eodiya.member.application.port.`in`.ResetPasswordUseCase
import com.klmin.eodiya.member.application.port.`in`.SignUpCommand
import com.klmin.eodiya.member.application.port.`in`.SignUpUseCase
import com.klmin.eodiya.member.application.port.`in`.WithdrawCommand
import com.klmin.eodiya.member.application.port.out.EmailCodePort
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.PasswordHashPort
import com.klmin.eodiya.member.application.port.out.PublishMemberEventPort
import com.klmin.eodiya.member.application.port.out.SaveMemberPort
import com.klmin.eodiya.member.domain.EmailCodePurpose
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
    private val emailCodePort: EmailCodePort,
    private val events: PublishMemberEventPort,
    private val clock: Clock,
) : SignUpUseCase,
    AuthenticateUseCase,
    ResetPasswordUseCase,
    ManageAccountUseCase,
    GetMembersUseCase {

    @Transactional
    override fun signUp(command: SignUpCommand): Member {
        val hash = passwordHashPort.hash(RawPassword(command.password).value)
        val member = Member.register(newId(), command.email, hash, command.nickname, clock.instant())
        // 다른 값이 모두 맞을 때만 코드를 쓴다. 닉네임을 고치느라 코드를 다시 받지 않게
        requireCode(member.email, EmailCodePurpose.SIGN_UP, command.code)
        if (!saveMemberPort.saveIfEmailUnused(member)) {
            throw ConflictException("이미 가입한 이메일입니다.")
        }
        events.saved(member)
        log.info("member signed up: id={}", member.id)
        return member
    }

    @Transactional
    override fun resetPassword(command: ResetPasswordCommand): Member {
        val hash = passwordHashPort.hash(RawPassword(command.newPassword).value)
        val email = Member.normalizeEmail(command.email)
        requireCode(email, EmailCodePurpose.RESET_PASSWORD, command.code)
        // 가입하지 않은 이메일로는 코드가 나가지 않으므로 여기서 없으면 짐작해서 맞힌 것이다
        val member = loadMemberPort.findByEmail(email) ?: throw wrongCode()
        saveMemberPort.updatePasswordHash(member.id, hash)
        log.info("password reset: id={}", member.id)
        return member
    }

    @Transactional
    override fun rename(memberId: UUID, nickname: String): Member = activeForUpdate(memberId).rename(nickname).also {
        saveMemberPort.update(it)
        events.saved(it)
    }

    @Transactional
    override fun changePassword(command: ChangePasswordCommand) {
        val hash = passwordHashPort.hash(RawPassword(command.newPassword).value)
        val member = activeForUpdate(command.memberId)
        member.requirePassword(command.currentPassword)
        saveMemberPort.updatePasswordHash(member.id, hash)
        log.info("password changed: id={}", member.id)
    }

    @Transactional
    override fun withdraw(command: WithdrawCommand) {
        val member = activeForUpdate(command.memberId)
        member.requirePassword(command.password)
        saveMemberPort.update(member.withdraw(clock.instant()))
        events.withdrawn(member.id)
        log.info("member withdrawn: id={}", member.id)
    }

    private fun activeForUpdate(id: UUID) = loadMemberPort.findActiveForUpdate(id) ?: throw MemberNotFoundException()

    private fun Member.requirePassword(password: String) {
        if (!passwordHashPort.matches(password, passwordHash)) throw DomainValidationException("비밀번호가 맞지 않습니다.")
    }

    private fun requireCode(email: String, purpose: EmailCodePurpose, code: String) {
        if (!emailCodePort.consume(email, purpose, code)) throw wrongCode()
    }

    private fun wrongCode() = DomainValidationException("인증 코드가 맞지 않거나 시간이 지났습니다.")

    override fun authenticate(email: String, password: String): Member? {
        val member = try {
            loadMemberPort.findByEmail(Member.normalizeEmail(email))
        } catch (_: DomainValidationException) {
            null
        }
        return member.takeIf { passwordHashPort.matches(password, it?.passwordHash) }
    }

    override fun getMember(id: UUID): Member = loadMemberPort.findById(id) ?: throw MemberNotFoundException()

    private companion object {
        private val log = LoggerFactory.getLogger(MemberService::class.java)
    }
}
