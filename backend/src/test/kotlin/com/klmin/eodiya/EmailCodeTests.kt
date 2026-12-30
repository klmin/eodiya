package com.klmin.eodiya

import com.klmin.eodiya.common.error.TooManyRequestsException
import com.klmin.eodiya.member.application.port.out.EmailCodePort
import com.klmin.eodiya.member.domain.EmailCodePurpose.RESET_PASSWORD
import com.klmin.eodiya.member.domain.EmailCodePurpose.SIGN_UP
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.data.redis.core.StringRedisTemplate
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class EmailCodeTests {

    @Autowired
    private lateinit var emailCodePort: EmailCodePort

    @Autowired
    private lateinit var redis: StringRedisTemplate

    private val email = "${UUID.randomUUID()}@example.com"

    @Test
    fun codeWorksOnceForItsPurposeOnly() {
        val code = emailCodePort.issue(email, SIGN_UP)

        assertThat(code).matches("[0-9]{6}")
        assertThat(redis.getExpire("eodiya:email-code:SIGN_UP:$email")).isBetween(1, 600)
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
}
