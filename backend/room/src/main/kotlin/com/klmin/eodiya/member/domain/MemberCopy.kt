package com.klmin.eodiya.member.domain

import java.util.UUID

/** member 서비스가 가진 회원의 사본. 방과 대화에 보일 이름만 둔다. */
data class MemberCopy(val id: UUID, val nickname: String, val withdrawn: Boolean) {
    companion object {
        const val WITHDRAWN_NICKNAME = "탈퇴한 회원"
    }
}
