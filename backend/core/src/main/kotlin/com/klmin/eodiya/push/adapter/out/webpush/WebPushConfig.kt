package com.klmin.eodiya.push.adapter.out.webpush

import com.klmin.eodiya.common.config.externalRestClient
import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.push.domain.PushMessage
import com.klmin.eodiya.push.domain.PushSubscription
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Duration

/** 개인키가 로그에 찍히지 않게 data class 로 만들지 않는다. */
@ConfigurationProperties("eodiya.push")
internal class PushProperties(val vapidPublicKey: String, val vapidPrivateKey: String, val vapidSubject: String)

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PushProperties::class)
internal class WebPushConfig {

    @Bean
    fun sendPushPort(properties: PushProperties, jsonMapper: JsonMapper, clock: Clock): SendPushPort = with(properties) {
        if (vapidPublicKey.isBlank() && vapidPrivateKey.isBlank()) return NoPush
        val signer = VapidSigner(vapidPublicKey.trim(), vapidPrivateKey.trim(), vapidSubject.trim(), clock)
        val restClient = externalRestClient(connectTimeout = Duration.ofSeconds(2), readTimeout = Duration.ofSeconds(5)).build()
        WebPushAdapter(restClient, signer, jsonMapper)
    }

    private object NoPush : SendPushPort {
        override val publicKey = null

        override fun send(subscription: PushSubscription, message: PushMessage) = true
    }
}
