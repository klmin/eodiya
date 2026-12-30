package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Member

interface SaveMemberPort {
    /** 이미 쓰는 이메일이면 저장하지 않고 false. */
    fun saveIfEmailUnused(member: Member): Boolean
}
