package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.member.application.port.`in`.AuthenticateUseCase
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.member.application.port.`in`.RequestEmailCodeUseCase
import com.klmin.eodiya.member.application.port.`in`.ResetPasswordUseCase
import com.klmin.eodiya.member.application.port.`in`.SignUpUseCase
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.ErrorResponseException
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api")
class MemberController(
    private val signUpUseCase: SignUpUseCase,
    private val authenticateUseCase: AuthenticateUseCase,
    private val getMembersUseCase: GetMembersUseCase,
    private val requestEmailCodeUseCase: RequestEmailCodeUseCase,
    private val resetPasswordUseCase: ResetPasswordUseCase,
    private val loginSession: LoginSession,
) {

    // 회사나 통신사처럼 여럿이 한 주소를 쓰는 경우를 생각해 넉넉하게 둔다
    @RateLimited("sign-up", limit = 20, periodSeconds = 3600, by = RateLimited.Caller.ADDRESS)
    @PostMapping("/members")
    @ResponseStatus(HttpStatus.CREATED)
    fun signUp(@Valid @RequestBody request: SignUpRequest): MemberResponse = MemberResponse.from(signUpUseCase.signUp(request.toCommand()))

    /** 가입했는지와 상관없이 항상 같은 응답을 준다. 안내는 메일로 간다. */
    @RateLimited("email-code", limit = 30, periodSeconds = 3600, by = RateLimited.Caller.ADDRESS)
    @PostMapping("/email-codes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun requestEmailCode(@Valid @RequestBody request: EmailCodeRequest) {
        requestEmailCodeUseCase.requestCode(request.email!!, request.purpose!!)
    }

    /** 비밀번호를 바꾸고 이 회원의 모든 기기를 로그아웃시킨다. */
    @RateLimited("reset-password", limit = 30, periodSeconds = 3600, by = RateLimited.Caller.ADDRESS)
    @PostMapping("/password-resets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun resetPassword(@Valid @RequestBody request: ResetPasswordRequest) {
        loginSession.closeAll(resetPasswordUseCase.resetPassword(request.toCommand()).id)
    }

    @GetMapping("/me")
    fun me(@CurrentMemberId memberId: UUID): MemberResponse = MemberResponse.from(getMembersUseCase.getMember(memberId))

    @RateLimited("login", limit = 30, periodSeconds = 600, by = RateLimited.Caller.ADDRESS)
    @PostMapping("/session")
    fun login(
        @Valid @RequestBody request: LoginRequest,
        servletRequest: HttpServletRequest,
        servletResponse: HttpServletResponse,
    ): MemberResponse {
        val member = authenticateUseCase.authenticate(request.email!!, request.password!!)
            ?: throw wrongCredentials()
        loginSession.open(member.id, servletRequest, servletResponse)
        // 확인하는 사이 비밀번호가 바뀌었으면 옛 비밀번호로 연 세션이다. closeAll 이 이 세션을 못 보고 지나갔을 수 있어 여기서 닫는다
        if (getMembersUseCase.getMember(member.id).passwordHash != member.passwordHash) {
            loginSession.close(servletRequest, servletResponse)
            throw wrongCredentials()
        }
        return MemberResponse.from(member)
    }

    @DeleteMapping("/session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun logout(servletRequest: HttpServletRequest, servletResponse: HttpServletResponse) {
        loginSession.close(servletRequest, servletResponse)
    }

    private fun wrongCredentials() = ErrorResponseException(
        HttpStatus.UNAUTHORIZED,
        ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "이메일이나 비밀번호가 맞지 않습니다."),
        null,
    )
}
