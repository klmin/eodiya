package com.klmin.eodiya.push.adapter.`in`.kafka

import com.klmin.eodiya.common.config.KafkaConfig
import com.klmin.eodiya.common.event.readEvent
import com.klmin.eodiya.push.application.port.`in`.ManagePushUseCase
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

@Component
class LoginEndedListener(private val managePushUseCase: ManagePushUseCase, private val jsonMapper: JsonMapper) {

    // 놓치면 로그아웃한 기기에 알림이 계속 가므로 될 때까지 다시 한다.
    // 메시지가 밀려 있어도 로그아웃은 바로 처리하게 그룹을 나눈다
    @KafkaListener(topics = ["eodiya.login"], groupId = "push-login", containerFactory = KafkaConfig.UNTIL_DONE)
    fun on(record: ConsumerRecord<String, String>) {
        val event = record.readEvent<LoginEnded>("login-ended.v1", jsonMapper) ?: return
        managePushUseCase.loginsEnded(event.memberId, event.loginIds)
    }

    private class LoginEnded(val memberId: UUID, val loginIds: List<String>)
}
