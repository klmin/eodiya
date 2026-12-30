package com.klmin.eodiya.member.adapter.out.security

import com.klmin.eodiya.member.application.port.out.PasswordHashPort
import org.springframework.security.crypto.factory.PasswordEncoderFactories
import org.springframework.stereotype.Component

@Component
internal class BCryptPasswordHashAdapter : PasswordHashPort {

    // 해시 앞에 {bcrypt} 가 붙어 나중에 알고리즘을 바꿔도 예전 해시를 확인할 수 있다
    private val encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder()
    private val dummyHash: String = hash("no-such-member")

    override fun hash(raw: String): String = checkNotNull(encoder.encode(raw))

    // 없는 회원이라고 바로 false 를 주면 응답 시간으로 가입 여부를 알 수 있다
    override fun matches(raw: String, hash: String?): Boolean = encoder.matches(raw, hash ?: dummyHash) && hash != null
}
