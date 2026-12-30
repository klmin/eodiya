package com.klmin.eodiya.common.outbox

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("eodiya.outbox")
class OutboxConfig {

    // 토픽을 자동으로 만들지 않으므로, Debezium 이 살아 있음을 알리는 토픽도 있어야 한다. 없으면 전송이 막혀 이벤트까지 멈춘다
    @Bean
    fun debeziumHeartbeatTopic(@Value("\${spring.application.name}") service: String) = TopicBuilder.name("__debezium-heartbeat.$service").partitions(1).compact().build()
}
