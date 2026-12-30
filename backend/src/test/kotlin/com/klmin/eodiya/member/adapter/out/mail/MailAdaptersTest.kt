package com.klmin.eodiya.member.adapter.out.mail

import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.member.domain.Mail
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import software.amazon.awssdk.awscore.exception.AwsErrorDetails
import software.amazon.awssdk.services.sesv2.SesV2Client
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest
import software.amazon.awssdk.services.sesv2.model.SendEmailResponse
import software.amazon.awssdk.services.sesv2.model.SesV2Exception
import java.util.function.Consumer

class MailAdaptersTest {

    private val mail = Mail("kim@example.com", "제목", "본문 123456")
    private val builder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(builder).build()

    @Test
    fun resendSendsJsonWithKey() {
        server.expect(requestTo("https://api.resend.com/emails"))
            .andExpect(header("Authorization", "Bearer re_test"))
            .andExpect(content().json("""{"from":"$FROM","to":["kim@example.com"],"subject":"제목","text":"본문 123456"}"""))
            .andRespond(withSuccess("""{"id":"1"}""", MediaType.APPLICATION_JSON))

        ResendMailAdapter(builder.build(), FROM, "re_test").send(mail)

        server.verify()
    }

    @Test
    fun failureKeepsTheAddressOutOfTheReason() {
        server.expect(requestTo("https://api.resend.com/emails"))
            .andRespond(withStatus(HttpStatus.FORBIDDEN).body("cannot send to kim@example.com"))

        assertThatThrownBy { ResendMailAdapter(builder.build(), FROM, "re_test").send(mail) }
            .isInstanceOfSatisfying(UnavailableException::class.java) { assertThat(it.reason).contains("resend", "403").doesNotContain("kim") }
    }

    @Test
    fun sesSendsPlainTextAndReportsErrorCode() {
        val client = mockk<SesV2Client>()
        lateinit var sent: SendEmailRequest
        every { client.sendEmail(any<Consumer<SendEmailRequest.Builder>>()) } answers {
            sent = SendEmailRequest.builder().applyMutation(firstArg()).build()
            SendEmailResponse.builder().build()
        }
        SesMailAdapter(client, FROM).send(mail)
        assertThat(sent.fromEmailAddress()).isEqualTo("=?UTF-8?B?7Ja065SU7JW8?= <no-reply@example.com>")
        assertThat(sent.destination().toAddresses()).containsExactly("kim@example.com")
        assertThat(sent.content().simple().body().text().data()).isEqualTo("본문 123456")

        every { client.sendEmail(any<Consumer<SendEmailRequest.Builder>>()) } throws
            SesV2Exception.builder().awsErrorDetails(AwsErrorDetails.builder().errorCode("MessageRejected").errorMessage("kim@example.com").build()).build()
        assertThatThrownBy { SesMailAdapter(client, FROM).send(mail) }
            .isInstanceOfSatisfying(UnavailableException::class.java) { assertThat(it.reason).isEqualTo("mail ses MessageRejected") }
    }

    private companion object {
        const val FROM = "어디야 <no-reply@example.com>"
    }
}
