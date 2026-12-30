package com.klmin.eodiya.member.application.port.`in`

import java.util.UUID

/** member 서비스에서 일어난 일로 사본을 맞춘다. 같은 일이 두 번 와도 된다. */
interface FollowMembersUseCase {
    fun saved(id: UUID, nickname: String)

    /** 이름을 지우고 모든 방에서 내보낸다. */
    fun withdrawn(id: UUID)
}
