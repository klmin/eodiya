package com.klmin.eodiya.nearby.adapter.out.http

import com.klmin.eodiya.common.config.externalRestClient
import com.klmin.eodiya.nearby.application.port.out.FindPlacesPort
import com.klmin.eodiya.nearby.application.port.out.GetWeatherPort
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import java.time.Duration

@Configuration(proxyBeanMethods = false)
internal class NearbyConfig {

    @Bean
    fun findPlacesPort(@Value("\${eodiya.nearby.kakao-rest-api-key}") apiKey: String): FindPlacesPort = if (apiKey.isBlank()) FindPlacesPort { _, _ -> null } else KakaoPlaceAdapter(restClient(), apiKey)

    @Bean
    fun getWeatherPort(): GetWeatherPort = OpenMeteoWeatherAdapter(restClient())

    // 둘을 차례로 불러도 화면이 기다리는 10초 안에 끝나야 한다
    private fun restClient() = externalRestClient(connectTimeout = Duration.ofSeconds(1), readTimeout = Duration.ofSeconds(3)).build()
}

private val log = LoggerFactory.getLogger(NearbyConfig::class.java)

/** 실패하면 null. 예외 메시지에는 좌표가 들어간 주소가 있으므로 무엇이 실패했는지만 남긴다. */
internal fun <T> orNull(service: String, call: () -> T): T? = try {
    call()
} catch (e: RestClientException) {
    log.warn("{} failed: {}", service, (e as? RestClientResponseException)?.statusCode ?: e.javaClass.simpleName)
    null
}
