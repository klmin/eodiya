package com.klmin.eodiya

import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.block.domain.Block
import com.klmin.eodiya.chat.application.port.`in`.DeleteMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.ReactUseCase
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.chat.domain.Reaction
import com.klmin.eodiya.common.outbox.Outbox
import com.klmin.eodiya.room.application.port.`in`.GetPresenceUseCase
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ManageRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.MuteRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ReadReceiptsUseCase
import com.klmin.eodiya.testing.EventExamples
import com.klmin.eodiya.testing.WalEvents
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

/** 내보낸 이벤트를 약속한 형식(events/)과 비교한다. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class OutboxEventTests {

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
    private lateinit var getPresenceUseCase: GetPresenceUseCase

    @Autowired
    private lateinit var leaveRoomUseCase: LeaveRoomUseCase

    @Autowired
    private lateinit var manageRoomUseCase: ManageRoomUseCase

    @Autowired
    private lateinit var muteRoomUseCase: MuteRoomUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @Autowired
    private lateinit var readMessagesUseCase: ReadMessagesUseCase

    @Autowired
    private lateinit var readReceiptsUseCase: ReadReceiptsUseCase

    @Autowired
    private lateinit var manageBlocksUseCase: ManageBlocksUseCase

    @Autowired
    private lateinit var reactUseCase: ReactUseCase

    @Autowired
    private lateinit var deleteMessageUseCase: DeleteMessageUseCase

    private lateinit var wal: WalEvents

    @BeforeEach
    fun openWal() {
        wal = WalEvents(jdbcClient, "outbox_event_tests")
    }

    @AfterEach
    fun closeWal() = wal.close()

    @Test
    fun announcesTheMessageInTheAgreedFormat() {
        val owner = testMembers.signUp("방장")
        val friend = testMembers.signUp("친구")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)

        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "어디야?"))

        val expected = EventExamples.messageSent(room.id, sender = owner, recipients = listOf(friend), seq = 1)
        assertThat(wal.take("message-sent.v1")).containsExactly(jsonMapper.readTree(expected))
        assertThat(jdbcClient.sql("select count(*) from outbox").query(Long::class.java).single()).isZero()
    }

    @Test
    fun callsThoseWhoMutedTheRoomButNotThoseWhoBlockedTheSender() {
        val owner = testMembers.signUp("방장")
        val muted = testMembers.signUp("알림 끔")
        val blocker = testMembers.signUp("차단함")
        val prefix = testMembers.signUp("방")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        listOf(muted, blocker, prefix).forEach { joinRoomUseCase.join(room.inviteCode.value, it) }
        muteRoomUseCase.setMuted(room.id, muted, true)
        manageBlocksUseCase.block(Block(blocker, owner))

        // 나와 방에 없는 사람은 부르지 못한다. 내 이름의 앞부분이 이름인 사람을 부른 것으로 보지도 않는다
        testMembers.signUp("남남")
        val text = "@알림 끔 @차단함 @방장 @남남 어디야?"
        sendMessageUseCase.send(SendMessageCommand(room.id, owner, text))

        val expected = EventExamples.messageSent(room.id, sender = owner, recipients = listOf(prefix), seq = 1, preview = text, mentioned = listOf(muted))
        assertThat(wal.take("message-sent.v1")).containsExactly(jsonMapper.readTree(expected))
    }

    @Test
    fun sendsOnlyTheBeginningOfTheText() {
        val owner = testMembers.signUp("방장")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room

        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "가".repeat(99) + "😀 뒷부분"))

        assertThat(wal.take("message-sent.v1").map { it["preview"].asString() }).containsExactly("가".repeat(99))
    }

    @Test
    fun announcesDeletionOnceWithoutTheText() {
        val owner = testMembers.signUp("방장")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "어디야?"))

        repeat(2) { deleteMessageUseCase.delete(room.id, 1, owner) }

        assertThat(wal.take("message-deleted.v1")).containsExactly(jsonMapper.readTree(EventExamples.messageDeleted(room.id, seq = 1)))
    }

    @Test
    fun announcesReactingOnlyWhenItChanged() {
        val owner = testMembers.signUp("방장")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "어디야?"))

        listOf(Reaction.OK, Reaction.OK, null, null).forEach { reactUseCase.react(room.id, 1, owner, it) }

        val expected = jsonMapper.readTree(EventExamples.reactionsChanged(room.id))
        assertThat(wal.take("reactions-changed.v1")).containsExactly(expected, expected)
    }

    @Test
    fun announcesReadingOnlyWhenSomethingNewWasRead() {
        val owner = testMembers.signUp("방장")
        val friend = testMembers.signUp("친구")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)
        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "어디야?"))

        readMessagesUseCase.markRead(room.id, owner, 1)
        listOf(1L, 1L, 0L, 99L).forEach { readMessagesUseCase.markRead(room.id, friend, it) }

        assertThat(wal.take("messages-read.v1")).containsExactly(jsonMapper.readTree(EventExamples.messagesRead(room.id)))
    }

    @Test
    fun turningOffReceiptsRefreshesRoomsOnceAndThenReadsSilently() {
        val owner = testMembers.signUp("방장")
        val friend = testMembers.signUp("친구")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)
        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "어디야?"))

        repeat(2) { readReceiptsUseCase.setEnabled(friend, false) }
        readMessagesUseCase.markRead(room.id, friend, 1)

        assertThat(wal.take("visibility-changed.v1")).containsExactly(jsonMapper.readTree(EventExamples.visibilityChanged(room.id)))
        assertThat(wal.take("messages-read.v1")).isEmpty()
    }

    @Test
    fun leavesOutThoseWhoMutedTheRoom() {
        val owner = testMembers.signUp("방장")
        val friend = testMembers.signUp("친구")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)

        muteRoomUseCase.setMuted(room.id, friend, true)
        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "꺼짐"))
        muteRoomUseCase.setMuted(room.id, friend, false)
        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "켜짐"))
        // 다시 들어오면 켜진 채로 시작한다
        muteRoomUseCase.setMuted(room.id, friend, true)
        leaveRoomUseCase.leave(room.id, friend)
        joinRoomUseCase.join(room.inviteCode.value, friend)
        sendMessageUseCase.send(SendMessageCommand(room.id, owner, "다시"))

        assertThat(wal.take("message-sent.v1").map { event -> event["recipientIds"].toList().map { it.asString() } })
            .containsExactly(emptyList(), listOf("$friend"), listOf("$friend"))
    }

    @Test
    fun announcesRenamingOnlyWhenTheNameChanges() {
        val owner = testMembers.signUp("방장")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room

        repeat(2) { manageRoomUseCase.rename(room.id, "우리 가족", owner) }

        assertThat(wal.take("room-renamed.v1")).containsExactly(jsonMapper.readTree(EventExamples.roomRenamed(room.id)))
    }

    @Test
    fun announcesHandingOverOnlyWhenTheOwnerChanges() {
        val owner = testMembers.signUp("방장")
        val friend = testMembers.signUp("친구")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        joinRoomUseCase.join(room.inviteCode.value, friend)

        manageRoomUseCase.handOver(room.id, owner, owner)
        manageRoomUseCase.handOver(room.id, friend, owner)

        assertThat(wal.take("room-owner-changed.v1")).containsExactly(jsonMapper.readTree(EventExamples.roomOwnerChanged(room.id)))
    }

    @Test
    fun announcesWhoCameAndWent() {
        val owner = testMembers.signUp("방장")
        val friend = testMembers.signUp("친구")
        val room = openRoomUseCase.open(OpenRoomCommand(owner, "가족")).room
        val ownerJoinedAt = joinedAt(room.id, owner)
        repeat(2) { joinRoomUseCase.join(room.inviteCode.value, friend) }
        val first = joinedAt(room.id, friend)
        leaveRoomUseCase.leave(room.id, friend)
        joinRoomUseCase.join(room.inviteCode.value, friend)
        val second = joinedAt(room.id, friend)
        manageRoomUseCase.removeParticipant(room.id, friend, owner)
        manageRoomUseCase.delete(room.id, owner)

        val joined = jsonMapper.readTree(EventExamples.participantJoined(room.id, friend))
        val left = listOf(friend to first, friend to second, owner to ownerJoinedAt).map { (id, joinedAt) -> jsonMapper.readTree(EventExamples.participantsLeft(room.id, id, joinedAt)) }
        assertThat(wal.take("participant")).containsExactly(joined, left[0], joined, left[1], left[2])
    }

    @Test
    fun isPartOfTheTransactionThatChangesTheData() {
        transactionTemplate.execute { status ->
            outbox.append("chat", UUID.randomUUID(), "test", mapOf("a" to 1))
            status.setRollbackOnly()
        }
        assertThat(wal.take("test")).isEmpty()
        assertThatThrownBy { outbox.append("chat", UUID.randomUUID(), "test", mapOf("a" to 1)) }.isInstanceOf(IllegalStateException::class.java)
    }

    // location 이 묻는 값과 이벤트의 값이 같아야 같은 참여인지 가릴 수 있다
    private fun joinedAt(roomId: UUID, memberId: UUID) = getPresenceUseCase.getPresence(roomId).participants.single { it.memberId == memberId }.joinedAt
}
