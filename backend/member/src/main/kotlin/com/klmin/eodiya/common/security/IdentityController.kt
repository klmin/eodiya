package com.klmin.eodiya.common.security

import io.swagger.v3.oas.annotations.Hidden
import jakarta.servlet.http.HttpSession
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 서비스끼리만 부른다. gateway 는 /api 만 밖에 연다. */
@Hidden
@RestController
@RequestMapping("/internal")
class IdentityController(private val identityIssuer: IdentityIssuer, private val gates: List<IdentityGate>, private val operators: Operators) {

    /** gateway 가 원래 요청과 같은 메서드로 부른다. 그래서 바꾸는 요청이면 CSRF 토큰도 여기서 확인된다. */
    @RequestMapping("/identity", produces = [MediaType.TEXT_PLAIN_VALUE])
    fun identity(@CurrentMemberId memberId: UUID, session: HttpSession): String {
        gates.forEach { it.check(memberId) }
        return identityIssuer.issue(memberId, session.id, operators.contains(memberId))
    }

    @GetMapping("/jwks")
    fun publicKeys(): Map<String, Any> = identityIssuer.publicKeys
}

/** 운영자인 회원들. 설정으로만 정하고 화면에서 바꿀 수 없다 (ADR 0047). */
fun interface Operators {
    fun contains(memberId: UUID): Boolean
}

/** 다른 서비스를 써도 되는 회원인지 본다. 여럿이면 모두 지나야 한다. 아니면 예외를 던지고, gateway 는 그 답을 그대로 준다. */
fun interface IdentityGate {
    fun check(memberId: UUID)
}
