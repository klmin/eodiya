package com.klmin.eodiya.gateway

import org.springframework.cloud.gateway.config.HttpClientCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Duration

/** 뒤의 서비스를 부르는 HttpClient. 라우트, WebSocket, Identity 필터가 같이 쓴다. */
@Configuration(proxyBeanMethods = false)
class HttpClientConfig {

    // 서비스가 다시 뜨면 주소가 바뀐다. Docker 의 DNS 는 10분을 기억하라고 답하므로, 그대로 두면 그동안 모두 503 이 된다
    @Bean
    fun shortDnsCache() = HttpClientCustomizer { client -> client.resolver { it.cacheMaxTimeToLive(DNS_CACHE) } }

    private companion object {
        val DNS_CACHE: Duration = Duration.ofSeconds(5)
    }
}
