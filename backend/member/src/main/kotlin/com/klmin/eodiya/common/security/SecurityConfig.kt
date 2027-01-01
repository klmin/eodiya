package com.klmin.eodiya.common.security

import jakarta.servlet.Filter
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.security.authorization.AuthorizationDecision
import org.springframework.security.config.ObjectPostProcessor
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configurers.oauth2.client.OAuth2LoginConfigurer
import org.springframework.security.core.Authentication
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.AuthenticationFailureHandler
import org.springframework.security.web.authentication.AuthenticationSuccessHandler
import org.springframework.security.web.authentication.logout.CompositeLogoutHandler
import org.springframework.security.web.authentication.logout.LogoutHandler
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.context.NullSecurityContextRepository
import org.springframework.security.web.context.SecurityContextHolderFilter
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy
import org.springframework.security.web.csrf.CsrfLogoutHandler
import org.springframework.security.web.csrf.CsrfTokenRepository
import org.springframework.security.web.savedrequest.NullRequestCache
import java.util.UUID

/**
 * 브라우저와 앱 화면은 httpOnly 세션 쿠키로 인증한다 (ADR 0002).
 * 쿠키로 인증하므로 CSRF 를 켠다. 프론트는 XSRF-TOKEN 쿠키 값을 X-XSRF-TOKEN 헤더로 돌려보낸다.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig(private val problems: SecurityProblems) {

    @Bean
    @Order(1)
    fun internalFilterChain(http: HttpSecurity, key: InternalApiKey): SecurityFilterChain = http.internalApi("/internal/members/**", key, problems)

    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        securityContextRepository: SecurityContextRepository,
        loginSession: ObjectProvider<LoginSession>,
        sso: SsoClient,
        ssoResult: SsoLoginResult,
        operators: ObjectProvider<Operators>,
    ): SecurityFilterChain = http
        .authorizeHttpRequests {
            it.requestMatchers(HttpMethod.POST, "/api/session", SsoProperties.LOGOUT_PATH).permitAll()
                .requestMatchers(HttpMethod.GET, SsoProperties.JWKS_PATH).permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error", "/actuator/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/internal/jwks").permitAll()
                .requestMatchers("/api/operator/**").access { login, _ -> AuthorizationDecision((login.get().principal as? UUID)?.let(operators.getObject()::contains) == true) }
                .anyRequest().authenticated()
        }
        // 로그아웃 알림은 브라우저가 아니라 로그인 서버가 보내고, 서명으로 확인한다
        .csrf { it.spa().ignoringRequestMatchers(SsoProperties.LOGOUT_PATH) }
        .addFilterBefore(loginLifetimeFilter(loginSession), SecurityContextHolderFilter::class.java)
        .oauth2Login { it.sso(sso, ssoResult) }
        .securityContext { it.securityContextRepository(securityContextRepository) }
        .requestCache { it.requestCache(NullRequestCache()) }
        .formLogin { it.disable() }
        .httpBasic { it.disable() }
        .logout { it.disable() }
        .exceptionHandling {
            it.authenticationEntryPoint(problems.unauthorized).accessDeniedHandler(problems.forbidden)
        }
        .build()

    // 로그인 서버에서 돌아온 요청을 확인하는 데까지만 맡긴다. 세션은 결과를 받은 LoginSession 이 열고, 토큰은 쓸 곳이 없어 두지 않는다
    private fun OAuth2LoginConfigurer<HttpSecurity>.sso(client: SsoClient, result: SsoLoginResult) {
        loginPage("/login")
            .clientRegistrationRepository(client.registrations)
            .authorizedClientRepository(KeepNoTokens)
            .authorizationEndpoint { it.authorizationRequestRepository(client.pendingLogins) }
            .redirectionEndpoint { it.baseUri(SsoProperties.CALLBACK_PATH) }
            .tokenEndpoint { it.accessTokenResponseClient(client.tokens) }
            .successHandler(result)
            .failureHandler(result)
            .withObjectPostProcessor(
                object : ObjectPostProcessor<OAuth2LoginAuthenticationFilter> {
                    override fun <O : OAuth2LoginAuthenticationFilter> postProcess(filter: O): O = filter.apply {
                        setSessionAuthenticationStrategy(NullAuthenticatedSessionStrategy())
                        setSecurityContextRepository(NullSecurityContextRepository())
                    }
                },
            )
    }

    private object KeepNoTokens : OAuth2AuthorizedClientRepository {
        override fun <T : OAuth2AuthorizedClient> loadAuthorizedClient(clientRegistrationId: String, principal: Authentication, request: HttpServletRequest): T? = null

        override fun saveAuthorizedClient(authorizedClient: OAuth2AuthorizedClient, principal: Authentication, request: HttpServletRequest, response: HttpServletResponse) = Unit

        override fun removeAuthorizedClient(clientRegistrationId: String, principal: Authentication, request: HttpServletRequest, response: HttpServletResponse) = Unit
    }

    private fun loginLifetimeFilter(loginSession: ObjectProvider<LoginSession>) = Filter { request, response, chain ->
        loginSession.getObject().closeIfTooOld(request as HttpServletRequest, response as HttpServletResponse)
        chain.doFilter(request, response)
    }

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
}

/** 로그인 서버에서 돌아온 결과를 받아 회원으로 이어 준다. */
interface SsoLoginResult :
    AuthenticationSuccessHandler,
    AuthenticationFailureHandler
