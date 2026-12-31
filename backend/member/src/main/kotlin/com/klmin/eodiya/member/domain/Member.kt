package com.klmin.eodiya.member.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.time.Instant
import java.util.UUID

/** 회원. 생성은 join(처음 로그인) / restore(저장된 회원) 로만 한다. 탈퇴하면 account 가 없다. */
class Member private constructor(
    val id: UUID,
    val account: Account?,
    val nickname: String,
    val createdAt: Instant,
    val withdrawnAt: Instant?,
) {
    fun rename(nickname: String) = Member(id, account, validateNickname(nickname), createdAt, withdrawnAt)

    /** 누구인지 알 수 있는 것을 모두 지운다. 남는 것은 보낸 메시지가 가리키는 id 뿐이다. */
    fun withdraw(now: Instant) = Member(id, null, WITHDRAWN_NICKNAME, createdAt, now)

    companion object {
        const val NICKNAME_MAX_LENGTH = 20
        const val WITHDRAWN_NICKNAME = "탈퇴한 회원"
        const val DEFAULT_NICKNAME = "새 회원"

        /** 로그인 서버의 닉네임은 규칙이 다를 수 있다. 맞지 않는다고 로그인을 막지 않고 맞춰서 받는다. 나중에 바꿀 수 있다. */
        fun join(id: UUID, account: Account, nickname: String?, now: Instant) = Member(id, account, fit(nickname), now, null)

        fun restore(id: UUID, account: Account?, nickname: String, createdAt: Instant, withdrawnAt: Instant? = null) = Member(id, account, nickname, createdAt, withdrawnAt)

        private fun fit(nickname: String?): String {
            // 이모지는 두 칸이라 가운데서 잘리면 저장할 수 없는 글자가 남는다
            val cut = nickname.orEmpty().trim().take(NICKNAME_MAX_LENGTH).dropLastWhile(Char::isHighSurrogate)
            return cut.trim().ifEmpty { DEFAULT_NICKNAME }
        }

        private fun validateNickname(nickname: String): String {
            val trimmed = nickname.trim()
            if (trimmed.isEmpty() || trimmed.length > NICKNAME_MAX_LENGTH) {
                throw DomainValidationException("닉네임은 1~${NICKNAME_MAX_LENGTH}자여야 합니다.")
            }
            return trimmed
        }
    }
}
