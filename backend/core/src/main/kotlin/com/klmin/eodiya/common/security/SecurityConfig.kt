package com.klmin.eodiya.common.security

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.security.web.authentication.logout.CompositeLogoutHandler
import org.springframework.security.web.authentication.logout.LogoutHandler
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy
import org.springframework.security.web.csrf.CsrfLogoutHandler
import org.springframework.security.web.csrf.CsrfTokenRepository
import org.springframework.security.web.savedrequest.NullRequestCache
import tools.jackson.databind.json.JsonMapper

/**
 * 브라우저와 앱 화면은 httpOnly 세션 쿠키로 인증한다 (ADR 0002).
 * 쿠키로 인증하므로 CSRF 를 켠다. 프론트는 XSRF-TOKEN 쿠키 값을 X-XSRF-TOKEN 헤더로 돌려보낸다.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig(private val jsonMapper: JsonMapper) {

    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        securityContextRepository: SecurityContextRepository,
    ): SecurityFilterChain = http
        .authorizeHttpRequests {
            it.requestMatchers(HttpMethod.POST, "/api/members", "/api/session", "/api/email-codes", "/api/password-resets").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error", "/actuator/**").permitAll()
                .anyRequest().authenticated()
        }
        .csrf { it.spa() }
        .securityContext { it.securityContextRepository(securityContextRepository) }
        .requestCache { it.requestCache(NullRequestCache()) }
        .formLogin { it.disable() }
        .httpBasic { it.disable() }
        .logout { it.disable() }
        .exceptionHandling {
            it.authenticationEntryPoint(problemEntryPoint()).accessDeniedHandler(problemAccessDeniedHandler())
        }
        .build()

    @Bean
    fun securityContextRepository(): SecurityContextRepository = HttpSessionSecurityContextRepository()

    @Bean
    fun sessionAuthenticationStrategy(): SessionAuthenticationStrategy = CompositeSessionAuthenticationStrategy(
        listOf(ChangeSessionIdAuthenticationStrategy(), CsrfAuthenticationStrategy(csrfTokenRepository())),
    )

    @Bean
    fun logoutHandler(): LogoutHandler = CompositeLogoutHandler(CsrfLogoutHandler(csrfTokenRepository()), SecurityContextLogoutHandler())

    // csrf.spa() 가 쓰는 것과 같은 쿠키(XSRF-TOKEN)를 다룬다
    private fun csrfTokenRepository(): CsrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse()

    private fun problemEntryPoint() = AuthenticationEntryPoint { _, response, _ ->
        response.writeProblem(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.")
    }

    private fun problemAccessDeniedHandler() = AccessDeniedHandler { _, response, _ ->
        response.writeProblem(HttpStatus.FORBIDDEN, "요청을 처리할 권한이 없습니다.")
    }

    private fun jakarta.servlet.http.HttpServletResponse.writeProblem(status: HttpStatus, detail: String) {
        this.status = status.value()
        contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        characterEncoding = Charsets.UTF_8.name()
        jsonMapper.writeValue(outputStream, ProblemDetail.forStatusAndDetail(status, detail))
    }
}
