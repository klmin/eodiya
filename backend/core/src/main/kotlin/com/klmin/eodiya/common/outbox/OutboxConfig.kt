package com.klmin.eodiya.common.outbox

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder

@Configuration(proxyBeanMethods = false)
class OutboxConfig {

    // 토픽을 자동으로 만들지 않으므로, Debezium 이 살아 있음을 알리는 토픽도 있어야 한다. 없으면 전송이 막혀 이벤트까지 멈춘다
    @Bean
    fun debeziumHeartbeatTopic() = TopicBuilder.name("__debezium-heartbeat.eodiya").partitions(1).compact().build()
}
