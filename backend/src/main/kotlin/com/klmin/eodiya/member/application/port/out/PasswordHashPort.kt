package com.klmin.eodiya.member.application.port.out

interface PasswordHashPort {
    fun hash(raw: String): String

    /** hash 가 null(없는 회원)이어도 있는 회원과 비슷한 시간을 쓰고 false 를 돌려준다. */
    fun matches(raw: String, hash: String?): Boolean
}
