package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.Member
import java.util.UUID

/** 회원을 바꾸는 트랜잭션 안에서 부른다. */
interface PublishMemberEventPort {
    /** 가입했거나 닉네임이 바뀌었다. */
    fun saved(member: Member)

    fun withdrawn(memberId: UUID)
}
