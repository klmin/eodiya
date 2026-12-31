package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface ManageAccountUseCase {
    fun rename(memberId: UUID, nickname: String): Member

    /** 개인정보를 지우고, 방에서도 나가게 알린다. 되돌릴 수 없다. 로그인 서버의 계정은 그대로 둔다. */
    fun withdraw(memberId: UUID)
}
