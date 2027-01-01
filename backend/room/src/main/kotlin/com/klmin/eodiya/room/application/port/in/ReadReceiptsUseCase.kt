package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

/** 읽음 표시. 회원마다 하나이고 모든 방에 해당한다. 끄면 내가 읽은 것도, 남이 읽은 것도 보이지 않는다. */
interface ReadReceiptsUseCase {
    fun isEnabled(memberId: UUID): Boolean

    fun setEnabled(memberId: UUID, enabled: Boolean)

    /** 탈퇴했다. */
    fun forget(memberId: UUID)
}
