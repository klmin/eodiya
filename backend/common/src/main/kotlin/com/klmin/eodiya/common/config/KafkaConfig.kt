package com.klmin.eodiya.common.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.listener.CommonErrorHandler
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.util.backoff.ExponentialBackOff
import java.time.Duration

@Configuration(proxyBeanMethods = false)
class KafkaConfig {

    // 잠깐의 장애(Redis 등)는 기다렸다 다시 한다. 그래도 안 되면 뒤의 이벤트가 막히지 않게 로그를 남기고 넘어간다
    @Bean
    fun kafkaErrorHandler(): CommonErrorHandler = DefaultErrorHandler(
        ExponentialBackOff().apply {
            initialInterval = Duration.ofSeconds(1).toMillis()
            maxInterval = Duration.ofSeconds(10).toMillis()
            maxElapsedTime = Duration.ofMinutes(1).toMillis()
        },
    )
}
