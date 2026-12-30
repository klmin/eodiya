package com.klmin.eodiya.common.outbox

import com.klmin.eodiya.common.id.newId
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronizationManager
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

/**
 * 다른 서비스에 알릴 이벤트를, 바뀐 데이터와 같은 트랜잭션에서 남긴다. 커밋되면 Debezium 이 Kafka 로 보낸다 (ADR 0012).
 * 한 번 이상 전달되므로 같은 이벤트가 두 번 갈 수 있다.
 */
@Component
@ConditionalOnProperty("eodiya.outbox")
class Outbox(private val jdbcClient: JdbcClient, private val jsonMapper: JsonMapper) {

    /** eodiya.<channel> 토픽으로 간다. key 가 같은 이벤트는 순서를 지킨다. */
    fun append(channel: String, key: UUID, type: String, payload: Any) {
        check(TransactionSynchronizationManager.isActualTransactionActive()) { "이벤트는 데이터를 바꾸는 트랜잭션 안에서 남긴다" }
        val id = newId()
        jdbcClient.sql("insert into outbox (id, aggregatetype, aggregateid, type, payload) values (?, ?, ?, ?, ?)")
            .params(id, channel, key.toString(), type, jsonMapper.writeValueAsString(payload))
            .update()
        // WAL 에 남은 것을 읽어 가므로 표에는 내용을 쌓지 않는다
        jdbcClient.sql("delete from outbox where id = ?").param(id).update()
    }
}
