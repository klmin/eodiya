package com.klmin.eodiya.room.domain

import java.security.SecureRandom
import java.util.Base64

/** 초대 링크에 들어가는 코드. 이것만 알면 들어올 수 있으므로 추측할 수 없게 128비트 난수로 만든다. */
@JvmInline
value class InviteCode(val value: String) {
    companion object {
        private const val BYTES = 16
        private val random = SecureRandom()

        fun generate(): InviteCode {
            val bytes = ByteArray(BYTES).also(random::nextBytes)
            return InviteCode(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes))
        }
    }
}
