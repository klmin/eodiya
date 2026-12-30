package com.klmin.eodiya.common.security

import org.springframework.security.authorization.AuthorizationDecision
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain

/** 서비스끼리 부르는 API 의 필터 체인. 사용자의 신원이 아니라 [InternalApiKey] 로 확인한다. 다른 체인보다 먼저(@Order(1)) 둔다. */
fun HttpSecurity.internalApi(pattern: String, key: InternalApiKey, problems: SecurityProblems): SecurityFilterChain = securityMatcher(pattern)
    .authorizeHttpRequests { it.anyRequest().access { _, context -> AuthorizationDecision(key.matches(context.request.getHeader(InternalApiKey.HEADER))) } }
    .csrf { it.disable() }
    .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
    .requestCache { it.disable() }
    .exceptionHandling { it.authenticationEntryPoint(problems.unauthorized).accessDeniedHandler(problems.forbidden) }
    .build()
