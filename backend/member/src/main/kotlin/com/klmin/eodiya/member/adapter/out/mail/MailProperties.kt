package com.klmin.eodiya.member.adapter.out.mail

import org.springframework.boot.context.properties.ConfigurationProperties

/** 키가 로그에 찍히지 않게 data class 로 만들지 않는다. */
@ConfigurationProperties("eodiya.mail")
internal class MailProperties(
    val provider: MailProvider,
    /** 보내는 주소. 서비스에서 인증한 도메인이어야 한다. 예: 어디야 <no-reply@example.com> */
    val from: String,
    val resendApiKey: String,
    val mailpitUrl: String,
)

internal enum class MailProvider {
    /** 로컬과 E2E. 밖으로 보내지 않고 화면(http://localhost:8025)에서 본다. */
    MAILPIT,
    RESEND,
    SES,
}
