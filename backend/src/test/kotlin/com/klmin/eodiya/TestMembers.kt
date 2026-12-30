package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.SignUpCommand
import com.klmin.eodiya.member.application.port.`in`.SignUpUseCase
import com.klmin.eodiya.member.application.port.out.EmailCodePort
import com.klmin.eodiya.member.application.port.out.SendMailPort
import com.klmin.eodiya.member.domain.EmailCodePurpose
import com.klmin.eodiya.member.domain.Mail
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** 이메일 확인까지 마친 회원을 만든다. */
class TestMembers(private val signUpUseCase: SignUpUseCase, private val emailCodePort: EmailCodePort) {
    fun signUp(nickname: String = "민", email: String = "${UUID.randomUUID()}@example.com"): UUID = signUpUseCase.signUp(SignUpCommand(email, PASSWORD, nickname, emailCodePort.issue(email, EmailCodePurpose.SIGN_UP))).id

    companion object {
        const val PASSWORD = "correct-horse"
    }
}

/** 보낸 메일을 받는 주소별로 마지막 하나만 둔다. */
class TestMailbox : SendMailPort {
    private val mails = ConcurrentHashMap<String, Mail>()

    override fun send(mail: Mail) {
        mails[mail.to] = mail
    }

    fun lastTo(email: String): Mail = mails.getValue(email)

    fun codeTo(email: String): String = checkNotNull(Regex("[0-9]{6}").find(lastTo(email).text)).value
}
