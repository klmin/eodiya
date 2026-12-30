package com.klmin.eodiya.common.security

import com.klmin.eodiya.common.outbox.Outbox
import org.apache.kafka.common.config.TopicConfig
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionOperations
import java.time.Duration
import java.util.UUID

/** 로그인이 끝난 것을, 로그인에 딸린 것(푸시 구독)을 가진 서비스에 알린다. 형식은 events/login-ended.v1.json */
@Component
class LoginEvents(private val outbox: Outbox, private val transaction: TransactionOperations) {

    /**
     * 세션을 지우기 전에 부른다. 세션은 Redis 에 있어 한 트랜잭션으로 묶을 수 없다.
     * 이 뒤에 실패하면 알림만 꺼지고, 순서가 반대면 로그아웃한 기기로 알림이 계속 갈 수 있다.
     */
    fun ending(memberId: UUID, sessionIds: Collection<String>) {
        if (sessionIds.isEmpty()) return
        transaction.executeWithoutResult {
            outbox.append(CHANNEL, memberId, "login-ended.v1", LoginEnded(memberId, sessionIds.map(::loginIdOf)))
        }
    }

    private data class LoginEnded(val memberId: UUID, val loginIds: List<String>)

    private companion object {
        const val CHANNEL = "login"
    }
}

@Configuration(proxyBeanMethods = false)
class LoginTopicConfig {

    // 받는 쪽이 오래 멈췄다 떠도 놓치지 않게, 로그인이 유지되는 가장 긴 시간만큼 둔다
    @Bean
    fun loginTopic() = TopicBuilder.name("eodiya.login")
        .partitions(3)
        .config(TopicConfig.RETENTION_MS_CONFIG, Duration.ofDays(14).toMillis().toString())
        .build()
}
