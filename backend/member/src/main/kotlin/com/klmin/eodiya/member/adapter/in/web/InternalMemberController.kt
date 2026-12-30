package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import io.swagger.v3.oas.annotations.Hidden
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 이름의 사본을 두는 서비스가, 가입 이벤트보다 먼저 온 회원을 물을 때 부른다. */
@Hidden
@RestController
class InternalMemberController(private val getMembersUseCase: GetMembersUseCase) {

    @GetMapping("/internal/members/{memberId}")
    fun get(@PathVariable memberId: UUID): MemberNameResponse {
        val member = getMembersUseCase.getMember(memberId)
        if (member.withdrawnAt != null) throw MemberNotFoundException()
        return MemberNameResponse(member.nickname)
    }
}

data class MemberNameResponse(val nickname: String)
