package com.klmin.eodiya

import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.common.error.NotFoundException
import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.member.application.MemberNotFoundException
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ListMyRoomsQuery
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.domain.Room
import com.klmin.eodiya.testing.EventExamples
import com.klmin.eodiya.testing.FakeMemberService
import org.apache.kafka.clients.producer.ProducerRecord
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertAll
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.kafka.core.KafkaTemplate
import org.testcontainers.junit.jupiter.Testcontainers
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** member 서비스에서 일어난 일(가입, 닉네임 변경, 탈퇴)이 방과 대화에 미치는 것을 Kafka 부터 DB 까지 이어서 확인한다. */
@SpringBootTest
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class MemberFollowTests {

    @Autowired
    private lateinit var kafkaTemplate: KafkaTemplate<String, String>

    @Autowired
    private lateinit var fakeMembers: FakeMemberService

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var openRoomUseCase: OpenRoomUseCase

    @Autowired
    private lateinit var joinRoomUseCase: JoinRoomUseCase

    @Autowired
    private lateinit var getRoomUseCase: GetRoomUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @Autowired
    private lateinit var readMessagesUseCase: ReadMessagesUseCase

    @AfterEach
    fun recover() {
        fakeMembers.down = false
    }

    @Test
    fun withdrawalLeavesEveryRoomAndErasesTheName() {
        val member = testMembers.signUp()
        val friend = testMembers.signUp("친구")
        val shared = open(member)
        joinRoomUseCase.join(shared.inviteCode.value, friend)
        val alone = open(member)
        sendMessageUseCase.send(SendMessageCommand(shared.id, member, "안녕"))

        repeat(2) { publish("member-withdrawn.v1", member, EventExamples.memberWithdrawn(member)) }

        eventually { assertThat(getRoomUseCase.getRoom(shared.id, friend).room.participants).hasSize(1) }
        assertThat(getRoomUseCase.getRoom(shared.id, friend).room.ownerId).isEqualTo(friend)
        assertThatThrownBy { joinRoomUseCase.getInvitation(alone.inviteCode.value) }.hasMessageContaining("방을 찾을 수 없습니다")
        val message = readMessagesUseCase.list(ListMessagesQuery(shared.id, friend, MessageCursor.Before(null), 10)).messages.single()
        assertThat(message.message.text).isEqualTo("안녕")
        assertThat(message.senderNickname).isEqualTo("탈퇴한 회원")
    }

    @Test
    fun renamingShowsInRooms() {
        val member = testMembers.signUp()
        val room = open(member)

        publish("member-saved.v1", member, EventExamples.memberSaved(member, "새 이름"))

        eventually { assertThat(getRoomUseCase.getRoom(room.id, member).nicknames).containsEntry(member, "새 이름") }
    }

    // 다시 온 예전 이벤트나, 아직 유효한 신원으로 온 요청이 탈퇴한 사람을 되살리면 안 된다
    @Test
    fun withdrawnMemberNeverComesBack() {
        val member = testMembers.signUp()
        val room = open(testMembers.signUp("친구"))
        fakeMembers.nicknames[member] = "민"
        testMembers.withdraw(member)
        publish("member-saved.v1", member, EventExamples.memberSaved(member, "민"))
        // 같은 키의 뒤 이벤트까지 처리됐으면 앞의 것도 처리됐다
        val next = generateSequence { UUID.randomUUID() }.first()
        publish("member-saved.v1", member, EventExamples.memberSaved(next, "다음"))
        eventually { assertThat(open(next).ownerId).isEqualTo(next) }

        assertThatThrownBy { joinRoomUseCase.join(room.inviteCode.value, member) }.isInstanceOf(MemberNotFoundException::class.java)
        assertThatThrownBy { open(member) }.isInstanceOf(MemberNotFoundException::class.java)
    }

    // 가입하자마자 방을 만들면 가입 이벤트보다 먼저 온다
    @Test
    fun asksForTheNameWhenTheEventIsLate() {
        val member = UUID.randomUUID()
        assertThatThrownBy { open(member) }.isInstanceOf(MemberNotFoundException::class.java)

        fakeMembers.nicknames[member] = "갓 가입"
        fakeMembers.down = true
        assertThatThrownBy { open(member) }.isInstanceOf(UnavailableException::class.java)
        fakeMembers.down = false
        val room = open(member)

        assertThat(getRoomUseCase.getRoom(room.id, member).nicknames).containsEntry(member, "갓 가입")
        // 한 번 알고 나면 member 가 멈춰도 된다
        fakeMembers.down = true
        open(member)
    }

    // 탈퇴와 겹친 참여, 메시지, 다른 사람의 나가기가 서로 기다리다 실패하거나 탈퇴한 사람을 방에 남기면 안 된다
    @Test
    fun withdrawingWhileJoiningAndChattingLeavesNobodyBehind() {
        repeat(15) {
            val member = testMembers.signUp()
            val friend = testMembers.signUp("친구")
            val mine = open(member)
            joinRoomUseCase.join(mine.inviteCode.value, friend)
            val other = open(friend)
            val ghost = open(friend)
            joinRoomUseCase.join(ghost.inviteCode.value, member)

            val errors = Executors.newVirtualThreadPerTaskExecutor().use { executor ->
                listOf<() -> Any>(
                    { testMembers.withdraw(member) },
                    { joinRoomUseCase.join(other.inviteCode.value, member) },
                    { openRoomUseCase.open(OpenRoomCommand(member, "새 방")) },
                    { sendMessageUseCase.send(SendMessageCommand(mine.id, member, "안녕")) },
                    { sendMessageUseCase.send(SendMessageCommand(ghost.id, member, "안녕")) },
                ).map { action -> executor.submit(Callable { runCatching { action() }.exceptionOrNull() }) }.map { it.get() }
            }

            assertAll(
                { assertThat(errors.first()).isNull() },
                { assertThat(errors.drop(1).filterNotNull()).allMatch { it is NotFoundException } },
                { assertThat(getRoomUseCase.listMyRooms(ListMyRoomsQuery(member, null, 10)).rooms).isEmpty() },
            )
        }
    }

    private fun open(owner: UUID): Room = openRoomUseCase.open(OpenRoomCommand(owner, "우리 가족")).room

    private fun publish(type: String, key: UUID, payload: String) {
        val record = ProducerRecord("eodiya.member", key.toString(), payload)
        record.headers().add("eventType", type.toByteArray())
        kafkaTemplate.send(record).get()
    }

    private fun eventually(assertion: () -> Unit) = await().atMost(Duration.ofSeconds(20)).untilAsserted(assertion)
}
