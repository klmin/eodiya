package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.member.application.port.`in`.ManageAccountUseCase
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 로그인한 회원이 자기 계정을 바꾼다. */
@RestController
@RequestMapping("/api/me")
class AccountController(
    private val manageAccountUseCase: ManageAccountUseCase,
    private val loginSession: LoginSession,
) {

    @RateLimited("rename", limit = 20, periodSeconds = 3600)
    @PutMapping("/nickname")
    fun rename(@CurrentMemberId memberId: UUID, @Valid @RequestBody request: RenameRequest): MemberResponse = MemberResponse.from(manageAccountUseCase.rename(memberId, request.nickname!!))

    /** 되돌릴 수 없다. 이 회원의 모든 기기가 로그아웃된다. */
    @RateLimited("withdraw", limit = 10, periodSeconds = 3600)
    @PostMapping("/withdrawal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun withdraw(@CurrentMemberId memberId: UUID, @Valid @RequestBody request: WithdrawRequest) {
        manageAccountUseCase.withdraw(request.toCommand(memberId))
        loginSession.closeAll(memberId)
    }
}
