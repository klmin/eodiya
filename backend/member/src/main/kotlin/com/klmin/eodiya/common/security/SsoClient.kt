package com.klmin.eodiya.common.security

import com.klmin.eodiya.common.config.externalRestClient
import com.klmin.eodiya.common.error.UnavailableException
import com.nimbusds.jose.jwk.JWKSet
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.http.converter.FormHttpMessageConverter
import org.springframework.security.oauth2.client.endpoint.NimbusJwtClientAuthenticationParametersConverter
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.client.registration.ClientRegistrations
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository
import org.springframework.security.oauth2.client.registration.SupplierClientRegistrationRepository
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository
import org.springframework.security.oauth2.core.ClientAuthenticationMethod
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter
import org.springframework.security.oauth2.core.oidc.OidcScopes
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.util.UriComponentsBuilder
import java.time.Duration

/** 로그인 서버(OIDC)의 클라이언트. 주소와 키는 로그인 서버가 알려 주는 것을 처음 쓸 때 받는다. 그 서버가 멈춰 있어도 이 서비스는 뜬다. */
@Component
@EnableConfigurationProperties(SsoProperties::class)
class SsoClient(private val properties: SsoProperties) {

    val registrations = SupplierClientRegistrationRepository { InMemoryClientRegistrationRepository(discover()) }

    /** 로그인을 시작한 브라우저에만 결과를 준다. 시작할 때 만든 값(state, nonce, PKCE)을 세션에 두고 돌아왔을 때 맞춰 본다. */
    val pendingLogins = HttpSessionOAuth2AuthorizationRequestRepository()

    // 로그인 서버는 자기 이름(issuer) 앞으로 쓴 것만 받는다
    private val assertion = NimbusJwtClientAuthenticationParametersConverter<OAuth2AuthorizationCodeGrantRequest> { properties.key }
        .apply { setJwtClientAssertionCustomizer { it.claims.audience(listOf(properties.issuer)) } }

    val tokens = RestClientAuthorizationCodeTokenResponseClient().apply {
        setRestClient(
            externalRestClient(connectTimeout = Duration.ofSeconds(2), readTimeout = Duration.ofSeconds(6))
                .configureMessageConverters { it.addCustomConverter(FormHttpMessageConverter()).addCustomConverter(OAuth2AccessTokenResponseHttpMessageConverter()) }
                .build(),
        )
        addParametersConverter { assertion.convert(it) ?: LinkedMultiValueMap() }
    }

    val publicKeys: Map<String, Any> = JWKSet(properties.key.toPublicJWK()).toJSONObject()

    val registration: ClientRegistration
        get() = try {
            checkNotNull(registrations.findByRegistrationId(SsoProperties.REGISTRATION_ID))
        } catch (e: RuntimeException) {
            throw UnavailableException("로그인 서버에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요.", "sso discovery: ${e.javaClass.simpleName}")
        }

    /** 로그인하러 갈 주소. */
    fun startLogin(request: HttpServletRequest, response: HttpServletResponse): String {
        registration
        val login = checkNotNull(DefaultOAuth2AuthorizationRequestResolver(registrations).resolve(request, SsoProperties.REGISTRATION_ID))
        pendingLogins.saveAuthorizationRequest(login, request, response)
        return login.authorizationRequestUri
    }

    /** 로그인 서버에서도 로그아웃하러 갈 주소. 그 서버를 쓰는 다른 서비스도 같이 로그아웃된다. 모르면 로그인 화면. */
    fun logoutUrl(idToken: String?): String {
        val endpoint = runCatching { registration.providerDetails.configurationMetadata["end_session_endpoint"] as? String }.getOrNull()
        if (idToken == null || endpoint == null) return properties.loginPage
        return UriComponentsBuilder.fromUriString(endpoint)
            .queryParam("id_token_hint", "{token}")
            .queryParam("post_logout_redirect_uri", "{page}")
            .encode().buildAndExpand(idToken, properties.loginPage).toUriString()
    }

    private fun discover(): ClientRegistration = ClientRegistrations.fromIssuerLocation(properties.issuer)
        .registrationId(SsoProperties.REGISTRATION_ID)
        .clientId(properties.clientId)
        .clientAuthenticationMethod(ClientAuthenticationMethod.PRIVATE_KEY_JWT)
        .clientSettings(ClientRegistration.ClientSettings.builder().requireProofKey(true).build())
        .scope(OidcScopes.OPENID)
        .redirectUri(properties.callback)
        .build()
}
