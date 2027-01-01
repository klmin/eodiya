package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.PublishMemberEventPort
import com.klmin.eodiya.member.application.port.out.SaveMemberPort
import com.klmin.eodiya.member.application.port.out.SuspensionPort
import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.Member
import com.klmin.eodiya.member.domain.SuspendedMember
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
    private val service = MemberService(members, members, NoSuspensions, RecordedEvents(), Clock.fixed(NOW, ZoneOffset.UTC))

    @Test
    fun joinsOnTheFirstSignInOnly() {
        val first = service.signIn(ACCOUNT, " 민 ")

        assertThat(first.nickname).isEqualTo("민")
        assertThat(service.signIn(ACCOUNT, "다른 이름").id).isEqualTo(first.id)
        assertThat(service.signIn(ACCOUNT.copy(issuer = "https://other.example"), "민").id).isNotEqualTo(first.id)
        assertThat(events).containsExactly("saved:민", "saved:민")
    }

    // 로그인 서버의 닉네임이 규칙에 맞지 않아도 들어올 수는 있어야 한다
    @Test
    fun fitsTheNicknameFromTheLoginServer() {
        fun nicknameOf(given: String?) = service.signIn(ACCOUNT.copy(subject = "${UUID.randomUUID()}"), given).nickname

        assertThat(nicknameOf("가".repeat(30))).isEqualTo("가".repeat(20))
        assertThat(nicknameOf("가".repeat(19) + "😀")).isEqualTo("가".repeat(19))
        assertThat(listOf(nicknameOf(null), nicknameOf("  "))).containsOnly("새 회원")
    }

    @Test
    fun renames() {
        val id = service.signIn(ACCOUNT, "민").id

        assertThat(service.rename(id, " 새 이름 ").nickname).isEqualTo("새 이름")
        assertThat(events).containsExactly("saved:민", "saved:새 이름")
        assertThat(service.getMember(id).nickname).isEqualTo("새 이름")
        listOf("가".repeat(21), " ").forEach { assertThatThrownBy { service.rename(id, it) }.isInstanceOf(DomainValidationException::class.java) }
    }

    @Test
    fun withdrawingErasesPersonalDataAndFreesTheAccount() {
        val id = service.signIn(ACCOUNT, "민").id
        events.clear()

        service.withdraw(id)

        assertThat(events).containsExactly("withdrawn:$id")
        val left = service.getMember(id)
        assertThat(left.account to left.nickname).isEqualTo(null to "탈퇴한 회원")
        listOf<() -> Any>({ service.withdraw(id) }, { service.rename(id, "민") })
            .forEach { assertThatThrownBy { it() }.isInstanceOf(MemberNotFoundException::class.java) }
        assertThat(service.signIn(ACCOUNT, "민").id).isNotEqualTo(id)
    }

    private inner class RecordedEvents : PublishMemberEventPort {
        override fun saved(member: Member) {
            events += "saved:${member.nickname}"
        }

        override fun withdrawn(memberId: UUID) {
            events += "withdrawn:$memberId"
        }
    }

    private object NoSuspensions : SuspensionPort {
        override fun findAll(before: UUID?, limit: Int) = emptyList<SuspendedMember>()

        override fun save(account: Account, suspendedAt: Instant) = Unit
        override fun delete(account: Account) = Unit
        override fun exists(memberId: UUID) = false
    }

    private class InMemoryMembers :
        LoadMemberPort,
        SaveMemberPort {
        private val store = mutableListOf<Member>()

        override fun findById(id: UUID) = store.find { it.id == id }

        override fun findByAccount(account: Account) = store.find { it.account == account }

        override fun findActiveForUpdate(id: UUID) = store.find { it.id == id && it.withdrawnAt == null }

        override fun update(member: Member) = store.replaceAll { if (it.id == member.id) member else it }

        override fun saveIfAccountUnused(member: Member) = findByAccount(member.account!!) == null && store.add(member)
    }

    private companion object {
        val ACCOUNT = Account("https://auth.example", "0b5a")
        val NOW: Instant = Instant.parse("2026-01-01T00:00:00Z")
    }
}
