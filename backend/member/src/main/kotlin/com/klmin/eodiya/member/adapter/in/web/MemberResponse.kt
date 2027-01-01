package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.member.domain.Member
import io.swagger.v3.oas.annotations.media.Schema
import java.util.UUID

data class MemberResponse(
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED) val id: UUID,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED) val nickname: String,
    /** 지금 판의 약관에 동의했는지. 아니면 동의를 받기 전까지 다른 서비스의 API 는 403 이다. */
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED) val agreedToTerms: Boolean,
    /** 운영자가 이용을 막았는지. 그러면 로그아웃과 탈퇴만 할 수 있다. */
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED) val suspended: Boolean,
    /** 운영 화면을 쓸 수 있는지. */
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED) val operator: Boolean,
) {
    companion object {
        fun from(member: Member, agreedToTerms: Boolean, suspended: Boolean, operator: Boolean) = MemberResponse(member.id, member.nickname, agreedToTerms, suspended, operator)
    }
}
