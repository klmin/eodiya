package com.klmin.eodiya.member.adapter.out.mail

import com.klmin.eodiya.member.application.port.out.SendMailPort
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.services.sesv2.SesV2Client
import java.net.http.HttpClient
import java.time.Duration

/** 메일을 무엇으로 보낼지 설정(eodiya.mail.provider) 하나로 고른다. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MailProperties::class)
internal class MailConfig {

    @Bean
    fun sendMailPort(properties: MailProperties): SendMailPort = with(properties) {
        when (provider) {
            MailProvider.MAILPIT -> MailpitMailAdapter(restClient().baseUrl(mailpitUrl).build())

            MailProvider.RESEND -> {
                require(from.isNotBlank() && resendApiKey.isNotBlank()) { "Resend 로 보내려면 MAIL_FROM 과 RESEND_API_KEY 가 필요합니다." }
                ResendMailAdapter(restClient().build(), from, resendApiKey)
            }

            MailProvider.SES -> {
                require(from.isNotBlank()) { "SES 로 보내려면 MAIL_FROM 이 필요합니다." }
                SesMailAdapter(sesClient(), from)
            }
        }
    }

    private fun restClient(): RestClient.Builder {
        val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()
        return RestClient.builder().requestFactory(JdkClientHttpRequestFactory(http).apply { setReadTimeout(TIMEOUT) })
    }

    // 자격 증명과 리전은 AWS 기본 순서로 찾는다. EC2 에서는 인스턴스의 IAM 역할을 쓰므로 키를 넣지 않는다
    private fun sesClient(): SesV2Client = SesV2Client.builder()
        .httpClientBuilder(UrlConnectionHttpClient.builder())
        .overrideConfiguration { it.apiCallTimeout(TIMEOUT) }
        .build()

    private companion object {
        // 화면은 10초까지 기다린다
        val TIMEOUT: Duration = Duration.ofSeconds(6)
    }
}
