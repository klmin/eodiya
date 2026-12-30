package com.klmin.eodiya.common.security

import io.swagger.v3.oas.annotations.Parameter
import org.springframework.security.core.annotation.AuthenticationPrincipal

/** 로그인한 회원 id(UUID). 경로나 본문으로 회원 id 를 받지 않으므로 다른 사람인 척할 수 없다. */
@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
@Parameter(hidden = true)
@AuthenticationPrincipal
annotation class CurrentMemberId
