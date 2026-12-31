package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Member

interface SaveMemberPort {
    /** 그 계정의 회원이 이미 있으면 저장하지 않고 false. */
    fun saveIfAccountUnused(member: Member): Boolean

    /** findActiveForUpdate 로 읽은 회원의 바뀐 값을 반영한다. */
    fun update(member: Member)
}
