package com.klmin.eodiya.push.adapter.out.webpush

import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import tools.jackson.databind.json.JsonMapper
import java.net.URI

internal class WebPushAdapter(
    private val restClient: RestClient,
    private val signer: VapidSigner,
    private val jsonMapper: JsonMapper,
) : SendPushPort {

    override val publicKey: String = signer.publicKey

    override fun send(subscription: PushSubscription, message: PushMessage): Boolean = try {
        val endpoint = URI(subscription.endpoint)
        val payload = jsonMapper.writeValueAsBytes(mapOf("title" to message.title, "body" to message.body, "roomId" to message.roomId))
        restClient.post().uri(endpoint)
            .header(HttpHeaders.AUTHORIZATION, signer.authorizationFor(endpoint))
            .header(HttpHeaders.CONTENT_ENCODING, "aes128gcm")
            .header("TTL", TTL_SECONDS.toString())
            .header("Urgency", "high")
            // 기기가 꺼져 있는 동안 쌓인 같은 방의 알림은 마지막 것만 남긴다. 32자까지 쓸 수 있다
            .header("Topic", message.roomId.toString().replace("-", ""))
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .body(WebPushEncryption.encrypt(payload, subscription.p256dh.fromBase64Url(), subscription.auth.fromBase64Url()))
            .retrieve()
            .toBodilessEntity()
        true
    } catch (e: RuntimeException) {
        val status = (e as? RestClientResponseException)?.statusCode?.value()
        // 예외 메시지에는 구독 주소가 들어 있을 수 있다
        if (status !in GONE) log.warn("push failed: {}", status ?: e.javaClass.simpleName)
        status !in GONE
    } catch (e: java.security.GeneralSecurityException) {
        log.warn("push failed: {}", e.javaClass.simpleName)
        false // 키가 잘못된 구독이라 다시 보내도 소용없다
    }

    private companion object {
        private val log = LoggerFactory.getLogger(WebPushAdapter::class.java)
        const val TTL_SECONDS = 24 * 60 * 60
        val GONE = setOf(404, 410)
    }
}
