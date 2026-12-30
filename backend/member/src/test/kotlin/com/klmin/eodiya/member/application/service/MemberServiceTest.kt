package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.member.application.port.`in`.ResetPasswordCommand
import com.klmin.eodiya.member.application.port.`in`.SignUpCommand
import com.klmin.eodiya.member.application.port.`in`.WithdrawCommand
import com.klmin.eodiya.member.application.port.out.EmailCodePort
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.PasswordHashPort
import com.klmin.eodiya.member.application.port.out.PublishMemberEventPort
import com.klmin.eodiya.member.application.port.out.SaveMemberPort
import com.klmin.eodiya.member.domain.EmailCodePurpose
import com.klmin.eodiya.member.domain.Member
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class MemberServiceTest {

    private val members = InMemoryMembers()
    private val events = mutableListOf<String>()
    private val service = MemberService(members, members, FakeHash, FakeCodes, RecordedEvents(), Clock.fixed(NOW, ZoneOffset.UTC))

    @Test
    fun signsUpWithNormalizedEmailAndHashedPassword() {
        val member = service.signUp(SignUpCommand(" Kim@Example.com ", PASSWORD, " 민 ", CODE))

        assertThat(member.email).isEqualTo("kim@example.com")
        assertThat(member.nickname).isEqualTo("민")
        assertThat(member.passwordHash).isEqualTo("hash:$PASSWORD")
    }

    @Test
    fun rejectsDuplicateEmailIgnoringCase() {
        service.signUp(SignUpCommand("kim@example.com", PASSWORD, "민", CODE))

        assertThatThrownBy { service.signUp(SignUpCommand("KIM@example.com", PASSWORD, "민2", CODE)) }
            .isInstanceOf(ConflictException::class.java)
    }

    @Test
    fun rejectsShortAndTooLongPassword() {
        assertThatThrownBy { service.signUp(SignUpCommand("a@b.c", "short", "민", CODE)) }.isInstanceOf(DomainValidationException::class.java)
        // 한글은 한 글자가 3바이트라 글자 수로는 짧아도 72바이트를 넘을 수 있다
        assertThatThrownBy { service.signUp(SignUpCommand("a@b.c", "가".repeat(25), "민", CODE)) }.isInstanceOf(DomainValidationException::class.java)
    }

    @Test
    fun authenticatesOnlyWithTheRightPassword() {
        val member = service.signUp(SignUpCommand("kim@example.com", PASSWORD, "민", CODE))

        assertThat(service.authenticate("KIM@example.com", PASSWORD)?.id).isEqualTo(member.id)
        assertThat(service.authenticate("kim@example.com", "wrong-password")).isNull()
        assertThat(service.authenticate("none@example.com", PASSWORD)).isNull()
        assertThat(service.authenticate("not-an-email", PASSWORD)).isNull()
    }

    @Test
    fun signUpAndResetNeedTheRightCode() {
        assertThatThrownBy { service.signUp(SignUpCommand("kim@example.com", PASSWORD, "민", "000000")) }.isInstanceOf(DomainValidationException::class.java)
        service.signUp(SignUpCommand("kim@example.com", PASSWORD, "민", CODE))
        assertThatThrownBy { service.resetPassword(ResetPasswordCommand("kim@example.com", "000000", "new-password")) }.isInstanceOf(DomainValidationException::class.java)
        assertThatThrownBy { service.resetPassword(ResetPasswordCommand("none@example.com", CODE, "new-password")) }.isInstanceOf(DomainValidationException::class.java)

        service.resetPassword(ResetPasswordCommand("KIM@example.com", CODE, "new-password"))

        assertThat(service.authenticate("kim@example.com", PASSWORD)).isNull()
        assertThat(service.authenticate("kim@example.com", "new-password")).isNotNull()
    }

    @Test
    fun renamesWithTheSameRuleAsSignUp() {
        val id = service.signUp(SignUpCommand("kim@example.com", PASSWORD, "민", CODE)).id

        assertThat(service.rename(id, " 새 이름 ").nickname).isEqualTo("새 이름")
        assertThat(events).containsExactly("saved:민", "saved:새 이름")
        assertThat(service.getMember(id).nickname).isEqualTo("새 이름")
        assertThatThrownBy { service.rename(id, "가".repeat(21)) }.isInstanceOf(DomainValidationException::class.java)
    }

    @Test
    fun withdrawingErasesPersonalDataAndFreesTheEmail() {
        val id = service.signUp(SignUpCommand("kim@example.com", PASSWORD, "민", CODE)).id
        assertThatThrownBy { service.withdraw(WithdrawCommand(id, "wrong-password")) }.isInstanceOf(DomainValidationException::class.java)
        assertThat(events).containsExactly("saved:민")
        events.clear()

        service.withdraw(WithdrawCommand(id, PASSWORD))

        assertThat(events).containsExactly("withdrawn:$id")
        val left = service.getMember(id)
        assertThat(listOf(left.email, left.passwordHash, left.nickname)).containsExactly("withdrawn:$id", "", "탈퇴한 회원")
        assertThat(service.authenticate("kim@example.com", PASSWORD)).isNull()
        assertThat(service.authenticate(left.email, "")).isNull()
        listOf<() -> Any>({ service.withdraw(WithdrawCommand(id, PASSWORD)) }, { service.rename(id, "민") })
            .forEach { assertThatThrownBy { it() }.isInstanceOf(MemberNotFoundException::class.java) }
        assertThat(service.signUp(SignUpCommand("kim@example.com", PASSWORD, "민", CODE)).id).isNotEqualTo(id)
    }

    private object FakeCodes : EmailCodePort {
        override fun issue(email: String, purpose: EmailCodePurpose) = CODE

        override fun giveBack(email: String, purpose: EmailCodePurpose) = Unit

        override fun consume(email: String, purpose: EmailCodePurpose, code: String) = code == CODE
    }

    private inner class RecordedEvents : PublishMemberEventPort {
        override fun saved(member: Member) {
            events += "saved:${member.nickname}"
        }

        override fun withdrawn(memberId: UUID) {
            events += "withdrawn:$memberId"
        }
    }

    private object FakeHash : PasswordHashPort {
        override fun hash(raw: String) = "hash:$raw"

        override fun matches(raw: String, hash: String?) = hash == hash(raw)
    }

    private class InMemoryMembers :
        LoadMemberPort,
        SaveMemberPort {
        private val store = mutableListOf<Member>()

        override fun findById(id: UUID) = store.find { it.id == id }

        override fun findByEmail(email: String) = store.find { it.email == email }

        override fun findActiveForUpdate(id: UUID) = store.find { it.id == id && it.withdrawnAt == null }

        override fun update(member: Member) = store.replaceAll { if (it.id == member.id) member else it }

        override fun saveIfEmailUnused(member: Member) = findByEmail(member.email) == null && store.add(member)

        override fun updatePasswordHash(id: UUID, passwordHash: String) = store.replaceAll {
            if (it.id == id) Member.restore(id, it.email, passwordHash, it.nickname, it.createdAt) else it
        }
    }

    private companion object {
        const val CODE = "123456"
        const val PASSWORD = "correct-horse"
        val NOW: Instant = Instant.parse("2026-01-01T00:00:00Z")
    }
}
