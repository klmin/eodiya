package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.member.application.port.`in`.SignUpCommand
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.PasswordHashPort
import com.klmin.eodiya.member.application.port.out.SaveMemberPort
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
    private val service = MemberService(members, members, FakeHash, Clock.fixed(NOW, ZoneOffset.UTC))

    @Test
    fun signsUpWithNormalizedEmailAndHashedPassword() {
        val member = service.signUp(SignUpCommand(" Kim@Example.com ", PASSWORD, " 민 "))

        assertThat(member.email).isEqualTo("kim@example.com")
        assertThat(member.nickname).isEqualTo("민")
        assertThat(member.passwordHash).isEqualTo("hash:$PASSWORD")
    }

    @Test
    fun rejectsDuplicateEmailIgnoringCase() {
        service.signUp(SignUpCommand("kim@example.com", PASSWORD, "민"))

        assertThatThrownBy { service.signUp(SignUpCommand("KIM@example.com", PASSWORD, "민2")) }
            .isInstanceOf(ConflictException::class.java)
    }

    @Test
    fun rejectsShortAndTooLongPassword() {
        assertThatThrownBy { service.signUp(SignUpCommand("a@b.c", "short", "민")) }.isInstanceOf(DomainValidationException::class.java)
        // 한글은 한 글자가 3바이트라 글자 수로는 짧아도 72바이트를 넘을 수 있다
        assertThatThrownBy { service.signUp(SignUpCommand("a@b.c", "가".repeat(25), "민")) }.isInstanceOf(DomainValidationException::class.java)
    }

    @Test
    fun authenticatesOnlyWithTheRightPassword() {
        val member = service.signUp(SignUpCommand("kim@example.com", PASSWORD, "민"))

        assertThat(service.authenticate("KIM@example.com", PASSWORD)?.id).isEqualTo(member.id)
        assertThat(service.authenticate("kim@example.com", "wrong-password")).isNull()
        assertThat(service.authenticate("none@example.com", PASSWORD)).isNull()
        assertThat(service.authenticate("not-an-email", PASSWORD)).isNull()
    }

    private object FakeHash : PasswordHashPort {
        override fun hash(raw: String) = "hash:$raw"

        override fun matches(raw: String, hash: String?) = hash == hash(raw)
    }

    private class InMemoryMembers :
        LoadMemberPort,
        SaveMemberPort {
        private val store = mutableListOf<Member>()

        override fun findByIds(ids: Collection<UUID>) = store.filter { it.id in ids }

        override fun findByEmail(email: String) = store.find { it.email == email }

        override fun saveIfEmailUnused(member: Member) = findByEmail(member.email) == null && store.add(member)
    }

    private companion object {
        const val PASSWORD = "correct-horse"
        val NOW: Instant = Instant.parse("2026-01-01T00:00:00Z")
    }
}
