package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.EmailCodePurpose

interface EmailCodePort {
    /** 새 코드를 만든다. 앞서 만든 코드는 못 쓰게 된다. 한 이메일로 너무 자주 만들면 TooManyRequestsException. */
    fun issue(email: String, purpose: EmailCodePurpose): String

    /** 메일이 나가지 못했을 때, 만든 횟수에서 뺀다. 늦게라도 도착할 수 있으니 코드는 그대로 둔다. */
    fun giveBack(email: String, purpose: EmailCodePurpose)

    /** 코드가 맞으면 써 버리고 true. 여러 번 틀리면 코드를 버린다. */
    fun consume(email: String, purpose: EmailCodePurpose, code: String): Boolean
}
