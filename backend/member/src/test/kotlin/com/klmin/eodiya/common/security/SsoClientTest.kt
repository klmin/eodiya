package com.klmin.eodiya.common.security

import com.klmin.eodiya.FakeSso
import com.klmin.eodiya.common.error.UnavailableException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.util.Base64

class SsoClientTest {

    @Test
    fun startsWithoutTheLoginServerAndStillLogsOut() {
        val client = SsoClient(properties(issuer = "http://localhost:1/eodiya"))

        assertThatThrownBy { client.registration }.isInstanceOf(UnavailableException::class.java)
        assertThat(client.logoutUrl("token")).isEqualTo("https://eodiya.example/login")
    }

    @Test
    fun pointsToTheLogoutPageOfTheLoginServer() {
        FakeSso().use { fake ->
            val client = SsoClient(properties(issuer = fake.issuer))

            assertThat(client.logoutUrl("a.b+c")).isEqualTo("${fake.issuer}/logout?id_token_hint=a.b%2Bc&post_logout_redirect_uri=https%3A%2F%2Feodiya.example%2Flogin")
            assertThat(client.logoutUrl(null)).isEqualTo("https://eodiya.example/login")
        }
    }

    @Test
    fun readsTheKeyAndPublishesOnlyItsPublicPart() {
        val key = Base64.getEncoder().encodeToString(KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().private.encoded)

        // 같은 키면 다시 떠도 이름(kid)이 같다
        assertThat(SsoClient(properties(clientKey = key)).publicKeys).isEqualTo(SsoClient(properties(clientKey = key)).publicKeys)
        val published = (SsoClient(properties(clientKey = key)).publicKeys["keys"] as List<*>).single() as Map<*, *>
        assertThat(published.keys.map { "$it" }).containsExactlyInAnyOrder("kty", "use", "alg", "kid", "n", "e")
    }

    @Test
    fun refusesToStartWithoutTheSettings() {
        assertThatThrownBy { properties(clientKey = "") }.hasMessageContaining("SSO_CLIENT_KEY")
        assertThatThrownBy { properties(clientKey = "c2VjcmV0") }.hasMessageContaining("SSO_CLIENT_KEY").hasMessageNotContaining("c2VjcmV0").hasNoCause()
    }

    private fun properties(issuer: String = "https://auth.example", clientKey: String = "random") = SsoProperties(issuer, "eodiya", clientKey, "https://eodiya.example/")
}
