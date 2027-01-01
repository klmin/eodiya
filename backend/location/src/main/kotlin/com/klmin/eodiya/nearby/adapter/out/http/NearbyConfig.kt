package com.klmin.eodiya.nearby.adapter.out.http

import com.klmin.eodiya.common.config.externalRestClient
import com.klmin.eodiya.nearby.application.port.out.FindPlacesPort
import com.klmin.eodiya.nearby.application.port.out.GetWeatherPort
import com.klmin.eodiya.nearby.domain.Place
import com.klmin.eodiya.nearby.domain.PlaceCategory
import com.klmin.eodiya.nearby.domain.Point
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.client.RestClientResponseException
import java.time.Duration

@Configuration(proxyBeanMethods = false)
internal class NearbyConfig {

    @Bean
    fun findPlacesPort(@Value("\${eodiya.nearby.kakao-rest-api-key}") apiKey: String): FindPlacesPort = if (apiKey.isBlank()) NoPlaces else KakaoPlaceAdapter(restClient(), apiKey.trim())

    @Bean
    fun getWeatherPort(): GetWeatherPort = OpenMeteoWeatherAdapter(restClient())

    // 둘을 차례로 불러도 화면이 기다리는 10초 안에 끝나야 한다
    private fun restClient() = externalRestClient(connectTimeout = Duration.ofSeconds(1), readTimeout = Duration.ofSeconds(3)).build()
}

/** 키가 없을 때. */
private object NoPlaces : FindPlacesPort {
    override fun find(center: Point, category: PlaceCategory): List<Place>? = null
    override fun search(name: String): List<Place>? = null
}

private val log = LoggerFactory.getLogger(NearbyConfig::class.java)

/** 어떤 실패든 null. 예외 메시지에는 좌표가 들어간 주소나 키가 있을 수 있으므로 무엇이 실패했는지만 남긴다. */
internal fun <T> orNull(service: String, call: () -> T): T? = try {
    call()
} catch (e: RuntimeException) {
    log.warn("{} failed: {}", service, (e as? RestClientResponseException)?.statusCode ?: e.javaClass.simpleName)
    null
}
