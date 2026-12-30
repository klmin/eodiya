package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.member.domain.Member
import io.swagger.v3.oas.annotations.media.Schema
import java.util.UUID

data class MemberResponse(
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED) val id: UUID,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED) val email: String,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED) val nickname: String,
) {
    companion object {
        fun from(member: Member) = MemberResponse(member.id, member.email, member.nickname)
    }
}
