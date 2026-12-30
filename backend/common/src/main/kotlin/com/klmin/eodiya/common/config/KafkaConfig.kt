package com.klmin.eodiya.common.config

import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory
import org.springframework.kafka.core.ConsumerFactory
import org.springframework.kafka.listener.CommonErrorHandler
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.util.backoff.ExponentialBackOff
import java.time.Duration

@Configuration(proxyBeanMethods = false)
class KafkaConfig {

    // 잠깐의 장애(Redis 등)는 기다렸다 다시 한다. 그래도 안 되면 뒤의 이벤트가 막히지 않게 로그를 남기고 넘어간다
    @Bean
    fun kafkaErrorHandler(): CommonErrorHandler = DefaultErrorHandler(backOff().apply { maxElapsedTime = Duration.ofMinutes(1).toMillis() })

    /** 놓치면 지워야 할 것이 남는 이벤트를 받을 때 쓴다. 장애가 길어도 넘어가지 않는다. 읽지 못하는 이벤트는 readEvent 가 먼저 거른다. */
    @Bean(UNTIL_DONE)
    fun untilDoneListenerContainerFactory(
        configurer: ConcurrentKafkaListenerContainerFactoryConfigurer,
        consumerFactory: ConsumerFactory<Any, Any>,
    ) = ConcurrentKafkaListenerContainerFactory<Any, Any>().apply {
        configurer.configure(this, consumerFactory)
        setCommonErrorHandler(DefaultErrorHandler(backOff()))
    }

    private fun backOff() = ExponentialBackOff().apply {
        initialInterval = Duration.ofSeconds(1).toMillis()
        maxInterval = Duration.ofSeconds(10).toMillis()
    }

    companion object {
        const val UNTIL_DONE = "untilDoneListenerContainerFactory"
    }
}
