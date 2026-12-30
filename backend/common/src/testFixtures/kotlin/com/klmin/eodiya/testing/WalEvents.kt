package com.klmin.eodiya.testing

import org.springframework.jdbc.core.simple.JdbcClient
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper

/** Debezium 이 읽는 것과 같은 WAL 에서 outbox 이벤트를 꺼낸다. 만든 뒤의 것만 보인다. */
class WalEvents(private val jdbcClient: JdbcClient, private val slot: String) : AutoCloseable {
    init {
        jdbcClient.sql("select pg_create_logical_replication_slot('$slot', 'test_decoding')").query().singleRow()
    }

    /** 부를 때마다 그동안 쌓인 것을 모두 비운다. */
    fun take(typePrefix: String): List<JsonNode> = jdbcClient.sql("select data from pg_logical_slot_get_changes('$slot', null, null)")
        .query { rs, _ -> rs.getString(1) }.list()
        .filter { it.startsWith("table public.outbox: INSERT") && "'$typePrefix" in it }
        .map { jacksonObjectMapper().readTree(it.substringAfter("payload[text]:'").removeSuffix("'").replace("''", "'")) }

    override fun close() {
        jdbcClient.sql("select pg_drop_replication_slot('$slot')").query().singleRow()
    }
}
