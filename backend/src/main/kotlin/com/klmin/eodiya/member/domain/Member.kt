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
) {
    companion object {
        const val EMAIL_MAX_LENGTH = 254
        const val NICKNAME_MAX_LENGTH = 20

        fun register(id: UUID, email: String, passwordHash: String, nickname: String, now: Instant) = Member(id, normalizeEmail(email), passwordHash, validateNickname(nickname), now)

        fun restore(id: UUID, email: String, passwordHash: String, nickname: String, createdAt: Instant) = Member(id, email, passwordHash, nickname, createdAt)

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
