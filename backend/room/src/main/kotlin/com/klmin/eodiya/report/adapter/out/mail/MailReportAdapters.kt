package com.klmin.eodiya.report.adapter.out.mail

import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.report.application.port.out.SendReportPort
import com.klmin.eodiya.report.domain.Report
import org.springframework.http.MediaType
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import software.amazon.awssdk.awscore.exception.AwsServiceException
import software.amazon.awssdk.core.SdkBytes
import software.amazon.awssdk.core.exception.SdkException
import software.amazon.awssdk.services.sesv2.SesV2Client
import software.amazon.awssdk.services.sesv2.model.Attachment
import software.amazon.awssdk.services.sesv2.model.AttachmentContentTransferEncoding
import java.util.Base64

private const val PHOTO_NAME = "photo.jpg"

/** 운영자가 자기 주소로 받는다. 보내는 주소를 따로 두면 인증할 것만 하나 늘어난다. */
internal class SesReportAdapter(private val client: SesV2Client, private val email: String) : SendReportPort {

    override val enabled = true

    override fun send(report: Report) {
        try {
            client.sendEmail { request ->
                request.fromEmailAddress(email)
                    .destination { it.toAddresses(email) }
                    .content { content ->
                        content.simple { mail ->
                            mail.subject { it.data(report.subject).charset("UTF-8") }
                                .body { body -> body.text { it.data(report.describe()).charset("UTF-8") } }
                                .attachments(listOfNotNull(report.message?.photo?.let(::attach)))
                        }
                    }
            }
        } catch (e: SdkException) {
            throw notSent("ses", (e as? AwsServiceException)?.awsErrorDetails()?.errorCode() ?: e.javaClass.simpleName)
        }
    }

    // 전송 인코딩을 정하지 않으면 7비트로 보내 사진이 깨진다
    private fun attach(photo: ByteArray): Attachment = Attachment.builder()
        .fileName(PHOTO_NAME)
        .contentType(MediaType.IMAGE_JPEG_VALUE)
        .contentTransferEncoding(AttachmentContentTransferEncoding.BASE64)
        .rawContent(SdkBytes.fromByteArray(photo))
        .build()
}

/** 로컬과 E2E. 밖으로 보내지 않고 화면(http://localhost:8025)에서 본다. */
internal class MailpitReportAdapter(private val restClient: RestClient, private val email: String) : SendReportPort {

    override val enabled = true

    override fun send(report: Report) {
        val address = mapOf("Email" to email)
        val mail = mapOf(
            "From" to address,
            "To" to listOf(address),
            "Subject" to report.subject,
            "Text" to report.describe(),
            "Attachments" to listOfNotNull(report.message?.photo?.let { mapOf("Filename" to PHOTO_NAME, "Content" to Base64.getEncoder().encodeToString(it)) }),
        )
        try {
            restClient.post().uri("/api/v1/send").contentType(MediaType.APPLICATION_JSON).body(mail).retrieve().toBodilessEntity()
        } catch (e: RestClientException) {
            throw notSent("mailpit", (e as? RestClientResponseException)?.statusCode?.toString() ?: e.javaClass.simpleName)
        }
    }
}

/** 받을 주소를 정하지 않았을 때. 신고만 안 되고 나머지는 그대로다. */
internal object NoReportMail : SendReportPort {
    override val enabled = false

    override fun send(report: Report) = throw notSent("none", "report email is not set")
}

// 서비스가 준 오류 문구에는 보내려던 내용이 들어 있을 수 있어 코드만 남긴다
private fun notSent(provider: String, code: String) = UnavailableException("신고를 보내지 못했습니다.", "mail $provider $code")
