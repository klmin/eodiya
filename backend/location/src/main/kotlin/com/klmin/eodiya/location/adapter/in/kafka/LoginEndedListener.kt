package com.klmin.eodiya.location.adapter.`in`.kafka

import com.klmin.eodiya.common.config.KafkaConfig
import com.klmin.eodiya.common.event.readEvent
import com.klmin.eodiya.location.application.port.`in`.EndLoginsUseCase
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

@Component
class LoginEndedListener(private val endLoginsUseCase: EndLoginsUseCase, private val jsonMapper: JsonMapper) {

    // 놓치면 로그아웃한 화면에 위치가 계속 가므로 될 때까지 다시 한다
    @KafkaListener(topics = ["eodiya.login"], groupId = "location-login", containerFactory = KafkaConfig.UNTIL_DONE)
    fun on(record: ConsumerRecord<String, String>) {
        record.readEvent<LoginEnded>("login-ended.v1", jsonMapper)?.let { endLoginsUseCase.end(it.loginIds) }
    }

    private class LoginEnded(val loginIds: List<String>)
}
