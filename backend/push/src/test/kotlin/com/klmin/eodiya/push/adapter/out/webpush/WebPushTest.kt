package com.klmin.eodiya.push.adapter.out.webpush

import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.http.HttpStatus
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.security.Signature
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@ExtendWith(OutputCaptureExtension::class)
class WebPushTest {

    private val signer = VapidSigner(PUBLIC, PRIVATE, "mailto:admin@example.com", Clock.fixed(Instant.ofEpochSecond(1_000), ZoneOffset.UTC))
    private val subscription = PushSubscription(ENDPOINT, BROWSER_KEY, AUTH)

    /** RFC 8291 부록 A 의 예. */
    @Test
    fun encryptsLikeTheStandardExample() {
        val body = WebPushEncryption.encrypt(
            "When I grow up, I want to be a watermelon".toByteArray(),
            BROWSER_KEY.fromBase64Url(),
            AUTH.fromBase64Url(),
            P256.keyPair(PUBLIC.fromBase64Url(), PRIVATE.fromBase64Url()),
            "DGv6ra1nlYgDCS1FRnbzlw".fromBase64Url(),
        )

        assertThat(body.toBase64Url()).isEqualTo(
            "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN",
        )
    }

    @Test
    fun signsForThePushService() {
        val (token, key) = signer.authorizationFor(URI(ENDPOINT)).removePrefix("vapid t=").split(", k=")
        val (header, claims, signature) = token.split(".")

        assertThat(key).isEqualTo(PUBLIC)
        assertThat(claims.fromBase64Url().decodeToString()).isEqualTo("""{"aud":"https://fcm.googleapis.com","exp":44200,"sub":"mailto:admin@example.com"}""")
        val verifier = Signature.getInstance("SHA256withECDSAinP1363Format")
        verifier.initVerify(P256.publicKey(PUBLIC.fromBase64Url()))
        verifier.update("$header.$claims".toByteArray())
        assertThat(verifier.verify(signature.fromBase64Url())).isTrue()
    }

    @Test
    fun rejectsKeysThatDoNotMatch() {
        assertThatThrownBy { VapidSigner(BROWSER_KEY, PRIVATE, "mailto:a@example.com", Clock.systemUTC()) }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun onlyGoneSubscriptionsAreGivenUp(output: CapturedOutput) {
        val builder = RestClient.builder()
        val server = MockRestServiceServer.bindTo(builder).build()
        val adapter = WebPushAdapter(builder.build(), signer, JsonMapper.shared())
        val message = PushMessage(UUID.fromString("019b0000-0000-7000-8000-000000000001"), "가족", "민: 어디야?")
        server.expect(requestTo(ENDPOINT))
            .andExpect(header("Content-Encoding", "aes128gcm"))
            .andExpect(header("TTL", "86400"))
            .andExpect(header("Topic", "019b0000000070008000000000000001"))
            .andRespond(withStatus(HttpStatus.CREATED))
        server.expect(requestTo(ENDPOINT)).andExpect(header("TTL", "1200")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS))
        server.expect(requestTo(ENDPOINT)).andRespond(withStatus(HttpStatus.GONE))

        assertThat(adapter.send(subscription, message)).isTrue()
        assertThat(adapter.send(subscription, message.copy(validFor = Duration.ofMinutes(20)))).isTrue()
        assertThat(adapter.send(subscription, message)).isFalse()
        assertThat(output.all).contains("push failed: 429").doesNotContain("secret-device", "어디야")
    }

    private companion object {
        const val ENDPOINT = "https://fcm.googleapis.com/fcm/send/secret-device"
        const val PUBLIC = "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8"
        const val PRIVATE = "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw"
        const val BROWSER_KEY = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"
        const val AUTH = "BTBZMqHH6r4Tts7J_aSIgg"
    }
}
