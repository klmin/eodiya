package com.klmin.eodiya.gateway

import io.micrometer.observation.ObservationPredicate
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext

@Configuration(proxyBeanMethods = false)
class ObservationConfig {

    // 메트릭 수집과 헬스체크가 http.server.requests 에 섞이면 오류율이 낮게 보인다
    @Bean
    fun skipActuatorObservations() = ObservationPredicate { _, context ->
        !(context is ServerRequestObservationContext && context.carrier?.uri?.path?.startsWith("/actuator") == true)
    }
}
