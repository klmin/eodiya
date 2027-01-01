package com.klmin.eodiya.member.adapter.`in`.web

import com.klmin.eodiya.common.security.LoginSession
import com.klmin.eodiya.member.application.port.`in`.SuspendMemberUseCase
import io.swagger.v3.oas.annotations.Hidden
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 운영자가 서버에서 infra/prod/operator.sh 로 부른다 (ADR 0036). */
@Hidden
@RestController
@RequestMapping("/internal/members/{memberId}/suspension")
class InternalSuspensionController(private val suspendMemberUseCase: SuspendMemberUseCase, private val loginSession: LoginSession) {

    /** 모든 기기가 로그아웃되어 푸시 알림과 열린 연결도 끊긴다. */
    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun suspend(@PathVariable memberId: UUID) {
        suspendMemberUseCase.suspend(memberId)
        loginSession.closeAll(memberId)
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun lift(@PathVariable memberId: UUID) = suspendMemberUseCase.lift(memberId)
}
