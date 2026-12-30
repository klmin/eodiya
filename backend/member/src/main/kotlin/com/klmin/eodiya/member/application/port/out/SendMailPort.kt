package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Mail

interface SendMailPort {
    /** 보내지 못하면 UnavailableException. */
    fun send(mail: Mail)
}
