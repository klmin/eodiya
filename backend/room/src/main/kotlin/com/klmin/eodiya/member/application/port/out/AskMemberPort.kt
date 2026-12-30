package com.klmin.eodiya.member.application.port.out

import java.util.UUID

interface AskMemberPort {
    /** member 서비스에 묻는다. 없거나 탈퇴했으면 null, 닿지 못하면 UnavailableException. */
    fun findNickname(id: UUID): String?
}
