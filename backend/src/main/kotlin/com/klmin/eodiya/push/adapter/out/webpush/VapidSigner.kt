package com.klmin.eodiya.push.adapter.out.webpush

import java.net.URI
import java.security.KeyPair
import java.security.Signature
import java.time.Clock
import java.time.Duration

/** 푸시 서비스에 이 서버가 보냈음을 증명한다 (RFC 8292). */
internal class VapidSigner(val publicKey: String, privateKey: String, private val subject: String, private val clock: Clock) {

    private val keys: KeyPair = P256.keyPair(publicKey.fromBase64Url(), privateKey.fromBase64Url())

    init {
        // 짝이 맞지 않으면 구독은 되는데 알림만 모두 거절당한다. 시작할 때 알아챈다
        val sample = "eodiya".toByteArray()
        require(
            signature { initVerify(keys.public) }.run {
                update(sample)
                verify(sign(sample))
            },
        ) { "VAPID 공개키와 개인키의 짝이 맞지 않습니다." }
        require(subject.startsWith("mailto:") || subject.startsWith("https://")) { "VAPID_SUBJECT 는 mailto: 나 https:// 로 시작해야 합니다." }
    }

    fun authorizationFor(endpoint: URI): String {
        val header = """{"typ":"JWT","alg":"ES256"}""".toByteArray().toBase64Url()
        val expiresAt = (clock.instant() + VALID_FOR).epochSecond
        val claims = """{"aud":"https://${endpoint.host}","exp":$expiresAt,"sub":"$subject"}""".toByteArray().toBase64Url()
        return "vapid t=$header.$claims.${sign("$header.$claims".toByteArray()).toBase64Url()}, k=$publicKey"
    }

    private fun sign(bytes: ByteArray): ByteArray = signature { initSign(keys.private) }.run {
        update(bytes)
        sign()
    }

    private fun signature(init: Signature.() -> Unit) = Signature.getInstance("SHA256withECDSAinP1363Format").apply(init)

    private companion object {
        // 24시간을 넘으면 거절된다
        val VALID_FOR: Duration = Duration.ofHours(12)
    }
}
