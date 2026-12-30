package com.klmin.eodiya.member.adapter.out.mail

import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.member.application.port.out.SendMailPort
import com.klmin.eodiya.member.domain.Mail
import org.springframework.http.MediaType
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import software.amazon.awssdk.awscore.exception.AwsServiceException
import software.amazon.awssdk.core.exception.SdkException
import software.amazon.awssdk.services.sesv2.SesV2Client
import java.util.Base64

internal class ResendMailAdapter(
    private val restClient: RestClient,
    private val from: String,
    private val apiKey: String,
) : SendMailPort {

    override fun send(mail: Mail) = restClient.post().uri("https://api.resend.com/emails")
        .headers { it.setBearerAuth(apiKey) }
        .sendJson("resend", mapOf("from" to from, "to" to listOf(mail.to), "subject" to mail.subject, "text" to mail.text))
}

internal class MailpitMailAdapter(private val restClient: RestClient) : SendMailPort {

    override fun send(mail: Mail) = restClient.post().uri("/api/v1/send").sendJson(
        "mailpit",
        mapOf(
            "From" to mapOf("Email" to "no-reply@eodiya.test"),
            "To" to listOf(mapOf("Email" to mail.to)),
            "Subject" to mail.subject,
            "Text" to mail.text,
        ),
    )
}

internal class SesMailAdapter(private val client: SesV2Client, from: String) : SendMailPort {

    private val from = encodeName(from)

    override fun send(mail: Mail) {
        try {
            client.sendEmail { request ->
                request.fromEmailAddress(from)
                    .destination { it.toAddresses(mail.to) }
                    .content { content ->
                        content.simple { message ->
                            message.subject { it.data(mail.subject).charset("UTF-8") }
                                .body { body -> body.text { it.data(mail.text).charset("UTF-8") } }
                        }
                    }
            }
        } catch (e: SdkException) {
            throw notSent("ses", (e as? AwsServiceException)?.awsErrorDetails()?.errorCode() ?: e.javaClass.simpleName)
        }
    }
}

// SES 는 보내는 이름에 한글이 있으면 인코딩해서 넣어야 한다 (RFC 2047). 이름은 45바이트까지 한 덩어리로 넣을 수 있다
private fun encodeName(from: String): String {
    val name = from.substringBefore('<').trim()
    if ('<' !in from || name.all { it.code < 128 }) return from
    val bytes = name.toByteArray()
    require(bytes.size <= 45) { "MAIL_FROM 의 이름은 45바이트(한글 15자)까지 쓸 수 있습니다." }
    return "=?UTF-8?B?${Base64.getEncoder().encodeToString(bytes)}?= <${from.substringAfter('<')}"
}

private fun RestClient.RequestBodySpec.sendJson(provider: String, body: Any) {
    try {
        contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity()
    } catch (e: RestClientException) {
        throw notSent(provider, (e as? RestClientResponseException)?.statusCode?.toString() ?: e.javaClass.simpleName)
    }
}

// 서비스가 준 오류 문구에는 받는 주소가 들어 있을 수 있어 코드만 남긴다
private fun notSent(provider: String, code: String) = UnavailableException("메일을 보내지 못했습니다. 잠시 후 다시 시도해 주세요.", "mail $provider $code")
