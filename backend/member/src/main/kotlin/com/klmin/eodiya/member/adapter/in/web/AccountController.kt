package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.common.security.Operators
import com.klmin.eodiya.member.application.port.`in`.AgreeToTermsUseCase
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.application.port.`in`.ManageAccountUseCase
import com.klmin.eodiya.member.application.port.`in`.SuspendMemberUseCase
import com.klmin.eodiya.member.domain.Member
import io.swagger.v3.oas.annotations.Parameter
import jakarta.servlet.http.HttpSession
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 로그인한 회원이 자기 계정을 보고 바꾼다. 비밀번호와 이메일은 로그인 서버에 있다. */
@RestController
@RequestMapping("/api/me")
class AccountController(
    private val getMembersUseCase: GetMembersUseCase,
    private val manageAccountUseCase: ManageAccountUseCase,
    private val agreeToTermsUseCase: AgreeToTermsUseCase,
    private val suspendMemberUseCase: SuspendMemberUseCase,
    private val loginSession: LoginSession,
    private val operators: Operators,
) {

    @GetMapping
    fun me(@CurrentMemberId memberId: UUID): MemberResponse = getMembersUseCase.getMember(memberId).toResponse()

    /** 가입하고 동의한 기록. 내 정보를 내려받을 때 쓴다. */
    @GetMapping("/record")
    fun record(@CurrentMemberId memberId: UUID): AccountRecordResponse = AccountRecordResponse.from(getMembersUseCase.getMember(memberId), agreeToTermsUseCase.getAgreements(memberId))

    @RateLimited("rename", limit = 20, periodSeconds = 3600)
    @PutMapping("/nickname")
    fun rename(@CurrentMemberId memberId: UUID, @Valid @RequestBody request: RenameRequest): MemberResponse = manageAccountUseCase.rename(memberId, request.nickname!!).toResponse()

    private fun Member.toResponse() = MemberResponse.from(this, agreeToTermsUseCase.hasAgreed(id), suspendMemberUseCase.isSuspended(id), operators.contains(id))

    @RateLimited("agree-to-terms", limit = 20, periodSeconds = 3600)
    @PutMapping("/terms-agreement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun agreeToTerms(@CurrentMemberId memberId: UUID, @Valid @RequestBody request: AgreeToTermsRequest) = agreeToTermsUseCase.agree(memberId, request.version!!)

    /** 지금 기기만 남기고 모두 로그아웃시킨다. */
    @RateLimited("close-other-sessions", limit = 20, periodSeconds = 3600)
    @DeleteMapping("/other-sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun closeOtherSessions(@CurrentMemberId memberId: UUID, @Parameter(hidden = true) session: HttpSession) = loginSession.closeOthers(memberId, session.id)

    /** 되돌릴 수 없다. 이 회원의 모든 기기가 로그아웃된다. */
    @RateLimited("withdraw", limit = 10, periodSeconds = 3600)
    @PostMapping("/withdrawal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun withdraw(@CurrentMemberId memberId: UUID) {
        manageAccountUseCase.withdraw(memberId)
        loginSession.closeAll(memberId)
    }
}

data class RenameRequest(
    @field:NotBlank @field:Size(max = Member.NICKNAME_MAX_LENGTH)
    val nickname: String?,
)

/** version: 화면이 보여 준 약관의 판. */
data class AgreeToTermsRequest(@field:NotBlank @field:Size(max = 20) val version: String?)
