package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.member.application.port.`in`.RequestEmailCodeUseCase
import com.klmin.eodiya.member.application.port.out.EmailCodePort
import com.klmin.eodiya.member.application.port.out.LoadMemberPort
import com.klmin.eodiya.member.application.port.out.SendMailPort
import com.klmin.eodiya.member.domain.EmailCodePurpose
import com.klmin.eodiya.member.domain.Mail
import com.klmin.eodiya.member.domain.Member
import org.springframework.stereotype.Service

/** 메일을 보내는 동안 DB 연결을 잡고 있지 않도록 트랜잭션을 열지 않는다. */
@Service
class EmailCodeService(
    private val loadMemberPort: LoadMemberPort,
    private val emailCodePort: EmailCodePort,
    private val sendMailPort: SendMailPort,
) : RequestEmailCodeUseCase {

    // 가입 여부와 상관없이 똑같이 코드를 만들고 메일을 하나 보낸다. 응답이나 걸리는 시간으로 가입 여부를 알 수 없다
    override fun requestCode(email: String, purpose: EmailCodePurpose) {
        val to = Member.normalizeEmail(email)
        val joined = loadMemberPort.findByEmail(to) != null
        val code = emailCodePort.issue(to, purpose)
        val mail =
            when (purpose) {
                EmailCodePurpose.SIGN_UP -> if (joined) alreadyJoined(to) else codeMail(to, "가입 인증 코드", code)
                EmailCodePurpose.RESET_PASSWORD -> if (joined) codeMail(to, "비밀번호 재설정 코드", code) else notJoined(to)
            }
        try {
            sendMailPort.send(mail)
        } catch (e: UnavailableException) {
            emailCodePort.giveBack(to, purpose)
            throw e
        }
    }

    private fun codeMail(to: String, title: String, code: String) = Mail(
        to,
        "[어디야] $title",
        "$title: $code\n\n10분 안에 입력해 주세요. 코드는 다른 사람에게 알려 주지 마세요.\n요청하지 않았다면 이 메일을 무시해 주세요.",
    )

    private fun alreadyJoined(to: String) = Mail(
        to,
        "[어디야] 이미 가입한 이메일이에요",
        "이 이메일로 이미 가입되어 있어요. 로그인하거나, 비밀번호가 기억나지 않으면 비밀번호 재설정을 이용해 주세요.\n요청하지 않았다면 이 메일을 무시해 주세요.",
    )

    private fun notJoined(to: String) = Mail(
        to,
        "[어디야] 가입하지 않은 이메일이에요",
        "비밀번호 재설정을 요청받았지만 이 이메일로 가입한 계정이 없어요. 다른 이메일로 가입했는지 확인해 주세요.\n요청하지 않았다면 이 메일을 무시해 주세요.",
    )
}
