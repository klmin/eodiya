package com.klmin.eodiya.member.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.time.Instant
import java.util.Locale
import java.util.UUID

/** 회원. 생성은 register(가입) / restore(저장된 회원) 로만 한다. 비밀번호는 해시만 갖는다. */
class Member private constructor(
    val id: UUID,
    val email: String,
    val passwordHash: String,
    val nickname: String,
    val createdAt: Instant,
    val withdrawnAt: Instant?,
) {
    fun rename(nickname: String) = Member(id, email, passwordHash, validateNickname(nickname), createdAt, withdrawnAt)

    /**
     * 누구인지 알 수 있는 것을 모두 지운다. 남는 것은 보낸 메시지가 가리키는 id 뿐이다.
     * 이메일 자리에 넣는 값은 이메일 형식이 아니어서 로그인하거나 비밀번호를 재설정할 수 없고, 쓰던 이메일로는 다시 가입할 수 있다.
     */
    fun withdraw(now: Instant) = Member(id, "withdrawn:$id", "", WITHDRAWN_NICKNAME, createdAt, now)

    companion object {
        const val EMAIL_MAX_LENGTH = 254
        const val NICKNAME_MAX_LENGTH = 20
        const val WITHDRAWN_NICKNAME = "탈퇴한 회원"

        fun register(id: UUID, email: String, passwordHash: String, nickname: String, now: Instant) = Member(id, normalizeEmail(email), passwordHash, validateNickname(nickname), now, null)

        fun restore(id: UUID, email: String, passwordHash: String, nickname: String, createdAt: Instant, withdrawnAt: Instant? = null) = Member(id, email, passwordHash, nickname, createdAt, withdrawnAt)

        /** 대소문자만 다른 주소로 두 번 가입하지 못하게 소문자로 맞춘다. 로그인할 때도 같은 규칙으로 찾는다. */
        fun normalizeEmail(email: String): String {
            val normalized = email.trim().lowercase(Locale.ROOT)
            if (normalized.length > EMAIL_MAX_LENGTH || !EMAIL.matches(normalized)) {
                throw DomainValidationException("이메일 형식이 올바르지 않습니다.")
            }
            return normalized
        }

        private fun validateNickname(nickname: String): String {
            val trimmed = nickname.trim()
            if (trimmed.isEmpty() || trimmed.length > NICKNAME_MAX_LENGTH) {
                throw DomainValidationException("닉네임은 1~${NICKNAME_MAX_LENGTH}자여야 합니다.")
            }
            return trimmed
        }

        private val EMAIL = Regex("[^@\\s]+@[^@\\s]+")
    }
}
