package com.klmin.eodiya.common.event

import org.apache.kafka.clients.consumer.ConsumerRecord
import org.slf4j.LoggerFactory
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.readValue

private val log = LoggerFactory.getLogger("com.klmin.eodiya.common.event")

/** 이 종류의 이벤트면 읽고, 다른 종류이거나 읽지 못하면 null. T 에는 쓰는 필드만 둔다 (events/README.md). */
inline fun <reified T : Any> ConsumerRecord<String, String>.readEvent(type: String, jsonMapper: JsonMapper): T? {
    if (header("eventType") != type) return null
    return try {
        jsonMapper.readValue<T>(value())
    } catch (e: JacksonException) {
        skipped(e)
        null
    }
}

// 다시 읽어도 같으므로 건너뛴다. 예외 메시지에는 이벤트의 내용이 들어 있을 수 있어 남기지 않는다
@PublishedApi
internal fun ConsumerRecord<*, *>.skipped(e: JacksonException) = log.error("unreadable event skipped: id={} {}", header("id"), e.javaClass.simpleName)

@PublishedApi
internal fun ConsumerRecord<*, *>.header(name: String): String? = headers().lastHeader(name)?.value()?.decodeToString()
