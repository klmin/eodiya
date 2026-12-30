package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

interface SaveMemberPort {
    /** 이미 쓰는 이메일이면 저장하지 않고 false. */
    fun saveIfEmailUnused(member: Member): Boolean

    /** findActiveForUpdate 로 읽은 회원의 바뀐 값을 반영한다. */
    fun update(member: Member)

    fun updatePasswordHash(id: UUID, passwordHash: String)
}
