package com.klmin.eodiya.member.domain

import com.klmin.eodiya.common.error.DomainValidationException

/** 해시하기 전 비밀번호. 로그나 예외 메시지에 값이 나가지 않게 toString 을 가린다. */
class RawPassword(val value: String) {
    init {
        if (value.length < MIN_LENGTH) {
            throw DomainValidationException("비밀번호는 ${MIN_LENGTH}자 이상이어야 합니다.")
        }
        // BCrypt 는 72바이트까지만 받는다
        if (value.toByteArray().size > MAX_BYTES) {
            throw DomainValidationException("비밀번호가 너무 깁니다.")
        }
    }

    override fun toString() = "RawPassword(****)"

    companion object {
        const val MIN_LENGTH = 8
        const val MAX_BYTES = 72
    }
}
