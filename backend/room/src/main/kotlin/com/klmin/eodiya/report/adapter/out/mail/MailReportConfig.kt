package com.klmin.eodiya.report.adapter.out.mail

import com.klmin.eodiya.common.config.externalRestClient
import com.klmin.eodiya.report.application.port.out.SendReportPort
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.services.sesv2.SesV2Client
import java.time.Duration

/** email 은 신고를 받는 주소. mailpitUrl 은 로컬에서만 넣고, 비어 있으면 SES 로 보낸다. */
@ConfigurationProperties("eodiya.report")
internal data class ReportProperties(val email: String, val mailpitUrl: String)

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ReportProperties::class)
internal class MailReportConfig {

    @Bean
    fun sendReportPort(properties: ReportProperties): SendReportPort = with(properties) {
        when {
            email.isBlank() -> NoReportMail
            mailpitUrl.isNotBlank() -> MailpitReportAdapter(externalRestClient(connectTimeout = Duration.ofSeconds(2), readTimeout = TIMEOUT).baseUrl(mailpitUrl).build(), email)
            else -> SesReportAdapter(sesClient(), email)
        }
    }

    // 자격 증명과 리전은 AWS 기본 순서로 찾는다. EC2 에서는 인스턴스의 IAM 역할을 쓰므로 키를 넣지 않는다
    private fun sesClient(): SesV2Client = SesV2Client.builder()
        .httpClientBuilder(UrlConnectionHttpClient.builder())
        .overrideConfiguration { it.apiCallTimeout(TIMEOUT) }
        .build()

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}
