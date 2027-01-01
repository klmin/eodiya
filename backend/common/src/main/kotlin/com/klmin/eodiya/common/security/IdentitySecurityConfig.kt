package com.klmin.eodiya.common.security

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain

/**
 * 세션을 모르는 서비스의 인증. gateway 가 넣어 준 서명된 신원(짧게 유효한 JWT)을 member 의 공개키로 확인한다 (ADR 0012).
 * CSRF 는 gateway 가 신원을 받을 때 member 가 쿠키와 함께 확인한다. 여기에는 쿠키가 오지 않는다.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("spring.security.oauth2.resourceserver.jwt.jwk-set-uri")
class IdentitySecurityConfig {

    @Bean
    fun identityFilterChain(http: HttpSecurity, problems: SecurityProblems): SecurityFilterChain = http
        .authorizeHttpRequests {
            it.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error", "/actuator/**").permitAll()
                .requestMatchers("/api/operator/**").hasRole(Identity.OPERATOR)
                .anyRequest().authenticated()
        }
        .csrf { it.disable() }
        .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
        .oauth2ResourceServer { server ->
            server.jwt { jwt -> jwt.jwtAuthenticationConverter { Identity.from(it) } }.authenticationEntryPoint(problems.unauthorized)
        }
        .exceptionHandling { it.authenticationEntryPoint(problems.unauthorized).accessDeniedHandler(problems.forbidden) }
        .build()
}
