package com.klmin.eodiya.common.security

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import org.springframework.boot.context.properties.ConfigurationProperties
import java.security.KeyFactory
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

/** 로그인 서버(OIDC)와의 약속. siteUrl 은 브라우저가 보는 이 서비스의 주소다. */
@ConfigurationProperties("eodiya.sso")
class SsoProperties(val issuer: String, val clientId: String, clientKey: String, siteUrl: String) {

    init {
        require(listOf(issuer, clientId, clientKey, siteUrl).none(String::isBlank)) { "SSO_ISSUER, SSO_CLIENT_ID, SSO_CLIENT_KEY, SITE_URL 을 정해야 합니다" }
    }

    /** 이 서비스임을 로그인 서버에 증명하는 키. 같은 비밀값을 나눠 갖지 않고, 로그인 서버는 공개키만 받아 간다. */
    val key: RSAKey = if (clientKey == RANDOM_KEY) named(RSAKeyGenerator(2048).generate()) else named(read(clientKey))

    val loginPage = "${siteUrl.trimEnd('/')}/login"
    val callback = "${siteUrl.trimEnd('/')}$CALLBACK_PATH"

    private fun named(key: RSAKey): RSAKey = RSAKey.Builder(key).keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256).keyIDFromThumbprint().build()

    private fun read(pkcs8: String): RSAKey = try {
        val keys = KeyFactory.getInstance("RSA")
        val private = keys.generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(pkcs8))) as RSAPrivateCrtKey
        val public = keys.generatePublic(RSAPublicKeySpec(private.modulus, private.publicExponent))
        RSAKey.Builder(public as RSAPublicKey).privateKey(private).build()
    } catch (_: Exception) {
        // 원래 예외에는 키의 일부가 들어 있을 수 있다
        throw IllegalArgumentException("SSO_CLIENT_KEY 는 RSA 개인키(PKCS#8)를 base64 로 적은 한 줄이어야 합니다")
    }

    companion object {
        const val REGISTRATION_ID = "sso"
        const val CALLBACK_PATH = "/api/login/sso/callback"
        const val JWKS_PATH = "/api/login/sso/jwks"
        const val LOGOUT_PATH = "/api/login/sso/logout"
        private const val RANDOM_KEY = "random"
    }
}
