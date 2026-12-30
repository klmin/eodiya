package com.klmin.eodiya.common.config

import org.slf4j.LoggerFactory
import org.springframework.boot.task.ThreadPoolTaskExecutorCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableAsync
import java.util.concurrent.RejectedExecutionHandler

@Configuration(proxyBeanMethods = false)
@EnableAsync
class AsyncConfig {

    // 밀렸을 때 거절 예외가 나면, 이미 저장한 일의 요청이 실패한 것처럼 보인다. 알림 같은 부가 작업이므로 버린다
    @Bean
    fun dropWhenFull() = ThreadPoolTaskExecutorCustomizer { executor ->
        executor.setRejectedExecutionHandler(RejectedExecutionHandler { _, _ -> log.warn("async task dropped: queue is full") })
    }

    private companion object {
        private val log = LoggerFactory.getLogger(AsyncConfig::class.java)
    }
}
