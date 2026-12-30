package com.klmin.eodiya

import com.klmin.eodiya.common.error.TooManyRequestsException
import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.member.application.port.out.EmailCodePort
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.SendMailPort
import com.klmin.eodiya.member.application.service.EmailCodeService
import com.klmin.eodiya.member.domain.EmailCodePurpose.RESET_PASSWORD
import com.klmin.eodiya.member.domain.EmailCodePurpose.SIGN_UP
import com.klmin.eodiya.member.domain.Mail
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.session.FindByIndexNameSessionRepository
import org.springframework.session.web.http.SessionRepositoryFilter
import org.testcontainers.junit.jupiter.Testcontainers
import java.security.MessageDigest
import java.util.HexFormat
import java.util.UUID

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class EmailCodeTests {

    @Autowired
    private lateinit var emailCodePort: EmailCodePort

    @Autowired
    private lateinit var redis: StringRedisTemplate

    @Autowired
    private lateinit var loadMemberPort: LoadMemberPort

    @Autowired
    private lateinit var loginSession: LoginSession

    @Autowired
    private lateinit var sessionFilter: SessionRepositoryFilter<*>

    @Autowired
    private lateinit var sessionRepository: FindByIndexNameSessionRepository<*>

    private val email = "${UUID.randomUUID()}@example.com"

    @Test
    fun codeWorksOnceForItsPurposeOnly() {
        val code = emailCodePort.issue(email, SIGN_UP)

        assertThat(code).matches("[0-9]{8}")
        val key = "eodiya:email-code:SIGN_UP:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(email.toByteArray()))
        assertThat(redis.getExpire(key)).isBetween(1, 600)
        assertThat(emailCodePort.consume(email, RESET_PASSWORD, code)).isFalse()
        assertThat(emailCodePort.consume(email, SIGN_UP, code)).isTrue()
        assertThat(emailCodePort.consume(email, SIGN_UP, code)).isFalse()
    }

    @Test
    fun fiveMissesDiscardTheCode() {
        val code = emailCodePort.issue(email, SIGN_UP)
        repeat(5) { assertThat(emailCodePort.consume(email, SIGN_UP, "wrong")).isFalse() }

        assertThat(emailCodePort.consume(email, SIGN_UP, code)).isFalse()
    }

    @Test
    fun limitsHowOftenOneAddressReceivesCodes() {
        repeat(5) { emailCodePort.issue(email, SIGN_UP) }

        assertThatThrownBy { emailCodePort.issue(email, SIGN_UP) }.isInstanceOf(TooManyRequestsException::class.java)
    }

    @Test
    fun mailThatCouldNotBeSentDoesNotCount() {
        val broken = object : SendMailPort {
            override fun send(mail: Mail) = throw UnavailableException("", "test")
        }
        val service = EmailCodeService(loadMemberPort, emailCodePort, broken)

        repeat(6) {
            assertThatThrownBy { service.requestCode(email, SIGN_UP) }.isInstanceOf(UnavailableException::class.java)
        }
    }

    // 로그인은 세션을 연 뒤 비밀번호를 다시 확인한다. 그때 이미 색인에 있어야 closeAll 과 겹쳐도 빠져나가지 못한다
    @Test
    fun openedSessionIsIndexedBeforeTheRequestEnds() {
        val memberId = UUID.randomUUID()
        var openSessions = 0

        sessionFilter.doFilter(MockHttpServletRequest(), MockHttpServletResponse()) { request, response ->
            loginSession.open(memberId, request as HttpServletRequest, response as HttpServletResponse)
            openSessions = sessionRepository.findByPrincipalName(memberId.toString()).size
        }

        assertThat(openSessions).isEqualTo(1)
        loginSession.closeAll(memberId)
        assertThat(sessionRepository.findByPrincipalName(memberId.toString())).isEmpty()
    }
}
