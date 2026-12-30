package com.klmin.eodiya

import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.common.outbox.Outbox
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.testing.EventExamples
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.junit.jupiter.Testcontainers
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

/** Debezium 이 읽는 것과 같은 WAL 에서 이벤트를 꺼내, 약속한 형식(events/)과 비교한다. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class MessageEventTests {

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    @Autowired
    private lateinit var jsonMapper: JsonMapper

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    private lateinit var outbox: Outbox

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var openRoomUseCase: OpenRoomUseCase

    @Autowired
    private lateinit var joinRoomUseCase: JoinRoomUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @BeforeEach
    fun createSlot() {
        jdbcClient.sql("select pg_create_logical_replication_slot('$SLOT', 'test_decoding')").query().singleRow()
    }

    @AfterEach
    fun dropSlot() {
        jdbcClient.sql("select pg_drop_replication_slot('$SLOT')").query().singleRow()
    }

    @Test
    fun announcesTheMessageInTheAgreedFormat() {
        val owner = testMembers.signUp("방장")
        val friend = testMembers.signUp("친구")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)

        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "어디야?"))

        val expected = EventExamples.messageSent(room.id, sender = owner, recipients = listOf(friend), seq = 1)
        assertThat(events().map { jsonMapper.readTree(it) }).containsExactly(jsonMapper.readTree(expected))
        assertThat(jdbcClient.sql("select count(*) from outbox").query(Long::class.java).single()).isZero()
    }

    @Test
    fun sendsOnlyTheBeginningOfTheText() {
        val owner = testMembers.signUp("방장")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room

        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "가".repeat(99) + "😀 뒷부분"))

        assertThat(events().map { jsonMapper.readTree(it)["preview"].asString() }).containsExactly("가".repeat(99))
    }

    @Test
    fun isPartOfTheTransactionThatChangesTheData() {
        transactionTemplate.execute { status ->
            outbox.append("chat", UUID.randomUUID(), "test", mapOf("a" to 1))
            status.setRollbackOnly()
        }
        assertThat(events()).isEmpty()
        assertThatThrownBy { outbox.append("chat", UUID.randomUUID(), "test", mapOf("a" to 1)) }.isInstanceOf(IllegalStateException::class.java)
    }

    private fun events(): List<String> = jdbcClient.sql("select data from pg_logical_slot_get_changes('$SLOT', null, null)")
        .query { rs, _ -> rs.getString(1) }.list()
        .filter { it.startsWith("table public.outbox: INSERT") }
        .map { it.substringAfter("payload[text]:'").removeSuffix("'").replace("''", "'") }

    private companion object {
        const val SLOT = "message_event_tests"
    }
}
