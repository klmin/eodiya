package com.klmin.eodiya.location.adapter.`in`.kafka

import com.klmin.eodiya.common.event.readEvent
import com.klmin.eodiya.location.application.port.`in`.EndLoginsUseCase
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

@Component
class LoginEndedListener(private val endLoginsUseCase: EndLoginsUseCase, private val jsonMapper: JsonMapper) {

    @KafkaListener(topics = ["eodiya.login"], groupId = "location-login")
    fun on(record: ConsumerRecord<String, String>) {
        record.readEvent<LoginEnded>("login-ended.v1", jsonMapper)?.let { endLoginsUseCase.end(it.loginIds) }
    }

    private class LoginEnded(val loginIds: List<String>)
}
