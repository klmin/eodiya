package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.member.application.port.`in`.AuthenticateUseCase
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.domain.Member
import io.mockk.every
import io.mockk.mockk
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.ErrorResponseException
import java.time.Instant
import java.util.UUID

class LoginDuringPasswordResetTest {

    @Test
    fun closesTheSessionOpenedWithTheOldPassword() {
        val id = UUID.randomUUID()
        fun member(hash: String) = Member.restore(id, "kim@example.com", hash, "민", Instant.EPOCH)
        val authenticate = mockk<AuthenticateUseCase> { every { authenticate(any(), any()) } returns member("old") }
        val getMembers = mockk<GetMembersUseCase> { every { getMember(id) } returns member("new") }
        val session = mockk<LoginSession>(relaxed = true)
        val controller = MemberController(mockk(), authenticate, getMembers, mockk(), mockk(), session)

        assertThatThrownBy { controller.login(LoginRequest("kim@example.com", "old-password"), MockHttpServletRequest(), MockHttpServletResponse()) }
            .isInstanceOf(ErrorResponseException::class.java)

        verifyOrder {
            session.open(id, any(), any())
            getMembers.getMember(id)
            session.close(any(), any())
        }
    }
}
