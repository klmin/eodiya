package com.klmin.eodiya.report.adapter.out.mail

import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.report.domain.Person
import com.klmin.eodiya.report.domain.Report
import com.klmin.eodiya.report.domain.ReportReason
import com.klmin.eodiya.report.domain.ReportedMessage
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import software.amazon.awssdk.awscore.exception.AwsErrorDetails
import software.amazon.awssdk.services.sesv2.SesV2Client
import software.amazon.awssdk.services.sesv2.model.AttachmentContentTransferEncoding
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest
import software.amazon.awssdk.services.sesv2.model.SendEmailResponse
import software.amazon.awssdk.services.sesv2.model.SesV2Exception
import java.time.Instant
import java.util.UUID
import java.util.function.Consumer

class SesReportAdapterTest {

    private val client = mockk<SesV2Client>()
    private val photo = byteArrayOf(1, 2, 3)
    private val report = Report.of(UUID.randomUUID(), UUID.randomUUID(), Person(UUID.randomUUID(), "민"), Person(UUID.randomUUID(), "친구"), ReportReason.ABUSE, "", Instant.EPOCH, ReportedMessage(1, "사진", Instant.EPOCH, photo))

    @Test
    fun sendsToTheOperatorWithThePhoto() {
        lateinit var sent: SendEmailRequest
        every { client.sendEmail(any<Consumer<SendEmailRequest.Builder>>()) } answers {
            sent = SendEmailRequest.builder().applyMutation(firstArg()).build()
            SendEmailResponse.builder().build()
        }

        SesReportAdapter(client, EMAIL).send(report)

        assertThat(sent.fromEmailAddress()).isEqualTo(EMAIL)
        assertThat(sent.destination().toAddresses()).containsExactly(EMAIL)
        val mail = sent.content().simple()
        assertThat(mail.subject().data() to mail.body().text().data()).isEqualTo(report.subject to report.describe())
        val attachment = mail.attachments().single()
        assertThat(attachment.rawContent().asByteArray()).isEqualTo(photo)
        assertThat(attachment.contentTransferEncoding()).isEqualTo(AttachmentContentTransferEncoding.BASE64)
    }

    @Test
    fun failureKeepsTheContentOutOfTheReason() {
        every { client.sendEmail(any<Consumer<SendEmailRequest.Builder>>()) } throws
            SesV2Exception.builder().awsErrorDetails(AwsErrorDetails.builder().errorCode("MessageRejected").errorMessage(EMAIL).build()).build()

        assertThatThrownBy { SesReportAdapter(client, EMAIL).send(report) }
            .isInstanceOfSatisfying(UnavailableException::class.java) { assertThat(it.reason).isEqualTo("mail ses MessageRejected") }
    }

    private companion object {
        const val EMAIL = "help@example.com"
    }
}
