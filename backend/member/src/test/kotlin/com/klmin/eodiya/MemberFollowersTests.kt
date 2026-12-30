package com.klmin.eodiya

import com.klmin.eodiya.common.security.InternalApiKey
import com.klmin.eodiya.member.application.port.`in`.ManageAccountUseCase
import com.klmin.eodiya.member.application.port.`in`.WithdrawCommand
import com.klmin.eodiya.testing.EventExamples
import com.klmin.eodiya.testing.WalEvents
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

/** 이름의 사본을 두는 서비스(room)가 기대는 약속. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class MemberFollowersTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var manageAccountUseCase: ManageAccountUseCase

    @Test
    fun announcesSignUpRenameAndWithdrawal() = WalEvents(jdbcClient, "member_followers_tests").use { events ->
        val id = testMembers.signUp("민")
        manageAccountUseCase.rename(id, "새 이름")
        manageAccountUseCase.withdraw(WithdrawCommand(id, TestMembers.PASSWORD))

        val expected = listOf(EventExamples.memberSaved(id, "민"), EventExamples.memberSaved(id, "새 이름"), EventExamples.memberWithdrawn(id))
        assertThat(events.take("member-")).containsExactlyElementsOf(expected.map(jsonMapper::readTree))
    }

    @Test
    fun answersNamesOfActiveMembersOnly() {
        val id = testMembers.signUp("민")
        ask(id).andExpect {
            status { isOk() }
            content { json("""{"nickname":"민"}""") }
        }

        manageAccountUseCase.withdraw(WithdrawCommand(id, TestMembers.PASSWORD))

        ask(id).andExpect { status { isNotFound() } }
        ask(UUID.randomUUID()).andExpect { status { isNotFound() } }
    }

    @Test
    fun opensOnlyWithTheKey() {
        val path = "/internal/members/${UUID.randomUUID()}"

        mockMvc.get(path).andExpect { status { isUnauthorized() } }
        mockMvc.get(path) { header(InternalApiKey.HEADER, "wrong") }.andExpect { status { isUnauthorized() } }
        // 로그인한 사용자도 부를 수 없다
        mockMvc.get(path) { with(user("member")) }.andExpect { status { isForbidden() } }
    }

    private fun ask(id: UUID) = mockMvc.get("/internal/members/$id") { header(InternalApiKey.HEADER, "local-only") }
}
