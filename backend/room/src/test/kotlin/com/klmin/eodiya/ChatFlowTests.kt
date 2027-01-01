package com.klmin.eodiya

import com.klmin.eodiya.chat.application.MessageNotFoundException
import com.klmin.eodiya.chat.application.port.`in`.CountChatUseCase
import com.klmin.eodiya.chat.application.port.`in`.DeleteMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.ListSentMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.ListSentMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.MessageListResult
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SearchMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.room.application.RoomNotFoundException
import com.klmin.eodiya.room.application.port.`in`.GetPresenceUseCase
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.JoinRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ListMyRoomsQuery
import com.klmin.eodiya.room.application.port.`in`.ManageRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.OpenRoomCommand
import com.klmin.eodiya.room.application.port.`in`.OpenRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ReadReceiptsUseCase
import com.klmin.eodiya.room.application.port.`in`.ReadResult
import com.klmin.eodiya.room.domain.Room
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
@ExtendWith(OutputCaptureExtension::class)
class ChatFlowTests {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var testMembers: TestMembers

    @Autowired
    private lateinit var openRoomUseCase: OpenRoomUseCase

    @Autowired
    private lateinit var getRoomUseCase: GetRoomUseCase

    @Autowired
    private lateinit var joinRoomUseCase: JoinRoomUseCase

    @Autowired
    private lateinit var leaveRoomUseCase: LeaveRoomUseCase

    @Autowired
    private lateinit var manageRoomUseCase: ManageRoomUseCase

    @Autowired
    private lateinit var sendMessageUseCase: SendMessageUseCase

    @Autowired
    private lateinit var deleteMessageUseCase: DeleteMessageUseCase

    @Autowired
    private lateinit var listSentMessagesUseCase: ListSentMessagesUseCase

    @Autowired
    private lateinit var countChatUseCase: CountChatUseCase

    @Autowired
    private lateinit var getPresenceUseCase: GetPresenceUseCase

    @Autowired
    private lateinit var readMessagesUseCase: ReadMessagesUseCase

    @Autowired
    private lateinit var readReceiptsUseCase: ReadReceiptsUseCase

    @Autowired
    private lateinit var jdbcClient: JdbcClient

    @Test
    fun outsiderCanNeitherReadNorSend() {
        val room = room(member())
        val outsider = member()

        assertThat(get(room.id, outsider, "")).isEqualTo(404)
        assertThat(post(room.id, outsider, """{"text":"안녕"}""")).isEqualTo(404)
        assertThat(getPresenceUseCase.getPresence(room.id).latestMessageSeq).isZero()
    }

    @Test
    fun listsWhatISentEvenInRoomsILeft() {
        val (owner, friend) = List(2) { member() }
        val rooms = List(2) { room(owner).also { joinRoomUseCase.join(it.inviteCode.value, friend) } }
        rooms.forEach { send(it, friend, "내 글") }
        send(rooms[0], owner, "남의 글")
        deleteMessageUseCase.delete(rooms[1].id, 1, friend)
        send(rooms[1], friend, "또 내 글")
        leaveRoomUseCase.leave(rooms[0].id, friend)

        val (messages, next) = listSentMessagesUseCase.listSent(ListSentMessagesQuery(friend, null))
        assertThat(messages.map { it.roomId to it.text }).containsExactly(rooms[0].id to "내 글", rooms[1].id to "또 내 글")
        assertThat(next).isNull()
        val first = listSentMessagesUseCase.listSent(ListSentMessagesQuery(friend, null, size = 1))
        assertThat(first.nextCursor).isEqualTo(messages[0].id)
        assertThat(listSentMessagesUseCase.listSent(ListSentMessagesQuery(friend, first.nextCursor, size = 1))).satisfies({
            assertThat(it.messages.single().id).isEqualTo(messages[1].id)
            assertThat(it.nextCursor).isNull()
        })
    }

    // 다른 테스트와 데이터베이스를 같이 쓰므로 늘어난 만큼만 본다
    @Test
    fun countsMessagesByTheDayInKorea() {
        val (owner, friend) = List(2) { member() }
        val rooms = List(2) { room(owner) }
        joinRoomUseCase.join(rooms[0].inviteCode.value, friend)
        val before = countChatUseCase.countDaily()
        send(rooms[0], owner, "하나")
        send(rooms[0], friend, "둘")
        send(rooms[1], owner, "셋")
        send(rooms[1], owner, "어제 것")
        jdbcClient.sql("update chat_messages set sent_at = (date_trunc('day', now() at time zone 'Asia/Seoul') - interval '1 minute') at time zone 'Asia/Seoul' where room_id = ? and seq = 2").param(rooms[1].id).update()

        val grown = countChatUseCase.countDaily().zip(before) { now, then ->
            assertThat(now.date).isEqualTo(then.date)
            listOf(now.messages - then.messages, now.senders - then.senders, now.rooms - then.rooms)
        }
        assertThat(grown).hasSize(14)
        assertThat(grown.take(3)).containsExactly(listOf(3, 2, 2), listOf(1, 1, 1), listOf(0, 0, 0))
    }

    @Test
    fun newcomersSeeOnlyMessagesSentAfterTheyJoined() {
        val owner = member("방장")
        val friend = member("친구")
        val room = room(owner)
        send(room, owner, "들어오기 전")
        joinRoomUseCase.join(room.inviteCode.value, friend)
        send(room, friend, "들어온 뒤")

        assertThat(texts(room, friend)).containsExactly("들어온 뒤")
        assertThat(texts(room, friend, MessageCursor.After(0))).containsExactly("들어온 뒤")
        assertThat(texts(room, owner)).containsExactly("들어오기 전", "들어온 뒤")

        leaveRoomUseCase.leave(room.id, friend)
        assertThatThrownBy { list(room, friend) }.isInstanceOf(RoomNotFoundException::class.java)
        assertThatThrownBy { send(room, friend, "나간 뒤") }.isInstanceOf(RoomNotFoundException::class.java)
        // 나간 사람의 메시지와 이름은 남는다
        assertThat(list(room, owner).messages.last().senderNickname).isEqualTo("친구")

        joinRoomUseCase.join(room.inviteCode.value, friend)
        assertThat(texts(room, friend)).isEmpty()
    }

    // 서버마다 시계가 다르면 보낸 시각과 들어온 시각의 순서가 실제와 뒤바뀔 수 있다
    @Test
    fun visibilityDoesNotDependOnClocks() {
        val owner = member()
        val friend = member()
        val room = room(owner)
        send(room, owner, "들어오기 전")
        jdbcClient.sql("update chat_messages set sent_at = sent_at + interval '1 hour' where room_id = ?").param(room.id).update()
        joinRoomUseCase.join(room.inviteCode.value, friend)
        send(room, friend, "들어온 뒤")
        jdbcClient.sql("update chat_messages set sent_at = sent_at - interval '1 hour' where sender_id = ?").param(friend).update()

        assertThat(texts(room, friend)).containsExactly("들어온 뒤")
        assertThat(texts(room, friend, MessageCursor.After(0))).containsExactly("들어온 뒤")
    }

    @Test
    fun readsBackwardAndForwardByCursor() {
        val owner = member()
        val room = room(owner)
        (1..5).forEach { send(room, owner, "$it") }

        val latest = list(room, owner, size = 2)
        assertThat(latest.seqs()).containsExactly(4, 5)
        val older = list(room, owner, MessageCursor.Before(latest.nextCursor), 2)
        assertThat(older.seqs()).containsExactly(2, 3)
        val oldest = list(room, owner, MessageCursor.Before(older.nextCursor), 2)
        assertThat(oldest.seqs()).containsExactly(1)
        assertThat(oldest.nextCursor).isNull()

        val newer = list(room, owner, MessageCursor.After(1), 3)
        assertThat(newer.seqs()).containsExactly(2, 3, 4)
        assertThat(list(room, owner, MessageCursor.After(newer.nextCursor!!), 3).seqs()).containsExactly(5)
    }

    // 여러 명이 동시에 보내는 동안 번호로 이어 읽어도 하나도 빠지지 않는다
    @Test
    fun followingBySeqNeverMissesConcurrentMessages() {
        val owner = member()
        val room = room(owner)
        val total = SENDERS * 15
        Executors.newFixedThreadPool(SENDERS + 1).use { pool ->
            val followed = pool.submit(
                Callable {
                    val seqs = mutableListOf<Long>()
                    while (seqs.size < total) seqs += list(room, owner, MessageCursor.After(seqs.lastOrNull() ?: 0)).seqs()
                    seqs
                },
            )
            val sent = (1..SENDERS).map { pool.submit { repeat(15) { send(room, owner, "x") } } }
            sent.forEach { it.get(30, TimeUnit.SECONDS) }
            assertThat(followed.get(10, TimeUnit.SECONDS)).isEqualTo((1L..total).toList())
        }
    }

    @Test
    fun countsUnreadMessagesAfterJoining() {
        val owner = member()
        val friend = member()
        val room = room(owner)
        send(room, owner, "들어오기 전")
        joinRoomUseCase.join(room.inviteCode.value, friend)
        fun unread(memberId: UUID) = getRoomUseCase.listMyRooms(ListMyRoomsQuery(memberId, null, 10)).rooms.single { it.room.id == room.id }.unreadCount
        assertThat(unread(friend)).isZero()

        repeat(3) { send(room, owner, "안녕") }
        assertThat(unread(friend)).isEqualTo(3)
        assertThat(unread(owner)).isZero()

        assertThat(markRead(room.id, friend, 3)).isEqualTo(204)
        assertThat(unread(friend)).isEqualTo(1)
        // 되돌아가지 않고, 아직 없는 메시지를 미리 읽은 것으로 하지도 않는다
        markRead(room.id, friend, 1)
        assertThat(unread(friend)).isEqualTo(1)
        markRead(room.id, friend, Long.MAX_VALUE)
        assertThat(unread(friend)).isZero()
        send(room, owner, "또 왔어")
        assertThat(unread(friend)).isEqualTo(1)

        assertThat(markRead(room.id, friend, -1)).isEqualTo(400)
        assertThat(markRead(room.id, member(), 1)).isEqualTo(404)
    }

    // 들어오기 전의 메시지는 볼 수 없으므로 읽은 것으로도 세지 않는다
    @Test
    fun tellsHowFarEachParticipantHasRead() {
        val owner = member()
        val friend = member()
        val room = room(owner)
        repeat(2) { send(room, owner, "들어오기 전") }
        joinRoomUseCase.join(room.inviteCode.value, friend)
        fun reads() = getPresenceUseCase.getPresence(room.id).reads
        assertThat(reads()).containsExactlyInAnyOrder(ReadResult(owner, 0, 2), ReadResult(friend, 2, 2))

        repeat(2) { send(room, owner, "안녕") }
        markRead(room.id, friend, 3)
        assertThat(reads()).containsExactlyInAnyOrder(ReadResult(owner, 0, 4), ReadResult(friend, 2, 3))
    }

    @Test
    fun turningOffReceiptsHidesWhatTheyRead() {
        val owner = member()
        val friend = member()
        val room = room(owner)
        joinRoomUseCase.join(room.inviteCode.value, friend)
        send(room, owner, "안녕")
        fun friendRead() = getPresenceUseCase.getPresence(room.id).reads.single { it.memberId == friend }
        fun unread() = getRoomUseCase.listMyRooms(ListMyRoomsQuery(friend, null, 1)).rooms.single().unreadCount

        readReceiptsUseCase.setEnabled(friend, false)
        markRead(room.id, friend, 1)

        // 남에게는 아직 읽지 않은 것과 같고, 안 읽은 수는 그대로 줄어든다
        assertThat(friendRead()).isEqualTo(ReadResult(friend, 0, 0, off = true))
        assertThat(unread()).isZero()

        readReceiptsUseCase.setEnabled(friend, true)
        assertThat(friendRead()).isEqualTo(ReadResult(friend, 0, 1))
    }

    @Test
    fun deletingKeepsThePlaceButNotTheText() {
        val owner = member()
        val friend = member()
        val room = room(owner)
        joinRoomUseCase.join(room.inviteCode.value, friend)
        send(room, owner, "비밀이야기")
        send(room, friend, "응")

        assertThat(delete(room.id, friend, 1)).isEqualTo(403)
        repeat(2) { assertThat(delete(room.id, owner, 1)).isEqualTo(204) }

        val seen = list(room, friend)
        assertThat(seen.messages.map { it.message.seq to it.message.deleted }).containsExactly(1L to true, 2L to false)
        assertThat(seen.messages.map { it.message.text }).containsExactly("", "응")
        assertThat(seen.deletedMessageCount).isEqualTo(1)
        assertThat(getPresenceUseCase.getPresence(room.id).deletedMessageCount).isEqualTo(1)
        assertThat(jdbcClient.sql("select text from chat_messages where room_id = ? and seq = 1").param(room.id).query(String::class.java).single()).isEmpty()
        assertThat(send(room, friend, "다음").message.seq).isEqualTo(3)
    }

    @Test
    fun repliesShowTheOriginalAsItIsNow() {
        val owner = member()
        val friend = member()
        val room = room(owner)
        joinRoomUseCase.join(room.inviteCode.value, friend)
        send(room, owner, "어디야?")
        val reply = reply(room, friend, "강남역", 1)
        assertThat(reply.replyTo?.message?.text).isEqualTo("어디야?")
        reply(room, owner, "응", 2)

        assertThat(list(room, friend).messages.map { it.replyTo?.message?.text }).containsExactly(null, "어디야?", "강남역")
        // 원래 메시지가 다른 페이지에 있어도 같이 온다
        assertThat(list(room, friend, MessageCursor.After(1), 1).messages.single().replyTo?.message?.text).isEqualTo("어디야?")

        delete(room.id, owner, 1)
        val original = list(room, friend).messages[1].replyTo!!.message
        assertThat(original.deleted).isTrue()
        assertThat(original.text).isEmpty()

        delete(room.id, friend, 2)
        assertThat(list(room, friend).messages.map { it.replyTo?.message?.seq }).containsExactly(null, null, 2L)
    }

    // 앞의 요청이 저장되는 사이에 다시 보내도 하나만 남는다
    @Test
    fun sendingAgainWithTheSameRequestIdKeepsOne() {
        val owner = member()
        val friend = member()
        val room = room(owner)
        joinRoomUseCase.join(room.inviteCode.value, friend)
        send(room, friend, "어디야?")
        val requestId = UUID.randomUUID()
        fun sendOnce(sender: UUID) = sendMessageUseCase.send(SendMessageCommand(room.id, sender, "강남역", replyToSeq = 1, requestId = requestId))

        val sent = Executors.newFixedThreadPool(SENDERS).use { pool -> (1..SENDERS).map { pool.submit(Callable { sendOnce(owner) }) }.map { it.get(30, TimeUnit.SECONDS) } }
        assertThat(sent.map { it.message.seq }).containsOnly(2)
        assertThat(sent.map { it.replyTo?.message?.text }).containsOnly("어디야?")
        assertThat(texts(room, friend)).containsExactly("어디야?", "강남역")

        // 다른 사람의 id 와는 겹쳐도 상관없다
        assertThat(sendOnce(friend).message.seq).isEqualTo(3)

        // 지운 뒤에 늦게 다시 와도 되살아나지 않는다
        delete(room.id, owner, 2)
        assertThat(sendOnce(owner).message.deleted).isTrue()
        assertThat(texts(room, friend)).containsExactly("어디야?", "", "강남역")

        // 나갔다 들어온 뒤에는 앞의 것이 보이지 않는다
        leaveRoomUseCase.leave(room.id, friend)
        assertThatThrownBy { sendOnce(friend) }.isInstanceOf(RoomNotFoundException::class.java)
        joinRoomUseCase.join(room.inviteCode.value, friend)
        assertThatThrownBy { sendOnce(friend) }.isInstanceOf(MessageNotFoundException::class.java)
    }

    @Test
    fun repliesNeverReachMessagesFromBeforeJoining() {
        val owner = member()
        val room = room(owner)
        send(room, owner, "들어오기 전")
        val friend = member()
        joinRoomUseCase.join(room.inviteCode.value, friend)
        reply(room, owner, "이어서", 1)

        assertThat(list(room, owner).messages.last().replyTo?.message?.text).isEqualTo("들어오기 전")
        assertThat(list(room, friend).messages.single().replyTo).isNull()

        // 볼 수 없는 것, 없는 것, 이번에 매길 번호에는 답장하지 못하고 번호도 쓰지 않는다
        listOf(1, 3, 99).forEach { assertThat(post(room.id, friend, """{"text":"응","replyToSeq":$it}""")).isEqualTo(404) }
        listOf(0, -1).forEach { assertThat(post(room.id, friend, """{"text":"응","replyToSeq":$it}""")).isEqualTo(400) }
        assertThat(post(room.id, friend, """{"text":"응","replyToSeq":2}""")).isEqualTo(201)
        assertThat(list(room, friend).seqs()).containsExactly(2, 3)
    }

    @Test
    fun searchFindsOnlyWhatTheMemberCanRead() {
        val owner = member("방장")
        val friend = member("친구")
        val room = room(owner)
        send(room, owner, "강남역 1번 출구")
        joinRoomUseCase.join(room.inviteCode.value, friend)
        send(room, owner, "강남역 2번 출구")
        val deleted = send(room, owner, "강남역 3번 출구").message.seq
        send(room, friend, "Cafe 100%")
        assertThat(delete(room.id, owner, deleted)).isEqualTo(204)

        assertThat(search(room, owner, "강남역").texts()).containsExactly("강남역 1번 출구", "강남역 2번 출구")
        assertThat(search(room, friend, " 강남역 ").texts()).containsExactly("강남역 2번 출구")
        assertThat(search(room, friend, "cafe").texts()).containsExactly("Cafe 100%")
        // %와 _는 아무 글자나 뜻하지 않는다
        assertThat(search(room, friend, "%").texts()).containsExactly("Cafe 100%")
        assertThat(search(room, friend, "_").texts()).isEmpty()

        assertThat(post(room.id, member(), """{"text":"강남역"}""", "/search")).isEqualTo(404)
        leaveRoomUseCase.leave(room.id, friend)
        assertThatThrownBy { search(room, friend, "강남역") }.isInstanceOf(RoomNotFoundException::class.java)
    }

    @Test
    fun searchReadsFromTheLatestByCursor() {
        val owner = member()
        val room = room(owner)
        (1..5).forEach { send(room, owner, "커피 $it") }

        val latest = search(room, owner, "커피", size = 2)
        assertThat(latest.texts()).containsExactly("커피 4", "커피 5")
        val older = search(room, owner, "커피", latest.nextCursor, size = 3)
        assertThat(older.texts()).containsExactly("커피 1", "커피 2", "커피 3")
        assertThat(older.nextCursor).isNull()
    }

    @Test
    fun deletesOnlyMessagesTheMemberCanSee() {
        val owner = member()
        val friend = member()
        val room = room(owner)
        joinRoomUseCase.join(room.inviteCode.value, friend)
        send(room, friend, "나가기 전")

        assertThat(delete(room.id, owner, 9)).isEqualTo(404)
        assertThat(delete(room.id, member(), 1)).isEqualTo(404)
        leaveRoomUseCase.leave(room.id, friend)
        assertThat(delete(room.id, friend, 1)).isEqualTo(404)
        joinRoomUseCase.join(room.inviteCode.value, friend)
        assertThat(delete(room.id, friend, 1)).isEqualTo(404)
        assertThat(texts(room, owner)).containsExactly("나가기 전")
    }

    // 지운 수가 빠지면 열려 있는 화면이 지운 것을 모르고, 번호가 겹치면 메시지를 잃는다
    @Test
    fun deletingWhileOthersSendLosesNothing() {
        val owner = member()
        val room = room(owner)
        repeat(20) { send(room, owner, "x") }
        Executors.newFixedThreadPool(SENDERS * 2).use { pool ->
            val deleting = (1L..20).map { seq -> pool.submit { delete(room.id, owner, seq) } }
            val sending = (1..20).map { pool.submit { send(room, owner, "y") } }
            (deleting + sending).forEach { it.get(30, TimeUnit.SECONDS) }
        }

        val seen = list(room, owner)
        assertThat(seen.seqs()).isEqualTo((1L..40).toList())
        assertThat(seen.messages.map { it.message.text }).isEqualTo(List(20) { "" } + List(20) { "y" })
        assertThat(seen.deletedMessageCount).isEqualTo(20)
    }

    @Test
    fun deletingTheRoomDeletesItsMessages() {
        val owner = member()
        val room = room(owner)
        send(room, owner, "안녕")

        manageRoomUseCase.delete(room.id, owner)

        assertThat(getPresenceUseCase.getPresence(room.id).latestMessageSeq).isZero()
    }

    @Test
    fun rejectsBadInputAndNeverLogsText(output: CapturedOutput) {
        val owner = member()
        val room = room(owner)

        assertThat(post(room.id, owner, """{"text":" "}""")).isEqualTo(400)
        assertThat(post(room.id, owner, "{}")).isEqualTo(400)
        assertThat(post(room.id, owner, """{"text":"\u0000"}""")).isEqualTo(400)
        assertThat(post(room.id, owner, """{"text":"비밀이야기${"가".repeat(1000)}"}""")).isEqualTo(400)
        assertThat(post(room.id, owner, """{"text":"비밀이야기"}""")).isEqualTo(201)
        assertThat(post(room.id, owner, """{"text":"비밀이야기"}""", "/search")).isEqualTo(200)
        assertThat(post(room.id, owner, """{"text":" "}""", "/search")).isEqualTo(400)
        assertThat(post(room.id, owner, """{"text":"\u0000"}""", "/search")).isEqualTo(400)
        assertThat(post(room.id, owner, """{"text":"비밀이야기${"가".repeat(50)}"}""", "/search")).isEqualTo(400)
        assertThat(post(room.id, owner, """{"text":"안녕","requestId":"아님"}""")).isEqualTo(400)
        assertThat(get(room.id, owner, "?before=3&after=1")).isEqualTo(400)
        assertThat(get(room.id, owner, "?size=101")).isEqualTo(400)

        assertThat(output.all).doesNotContain("비밀이야기")
    }

    private fun member(nickname: String = "민"): UUID = testMembers.signUp(nickname)

    private fun room(owner: UUID): Room = openRoomUseCase.open(OpenRoomCommand(owner, "강남역")).room

    private fun send(room: Room, sender: UUID, text: String) = sendMessageUseCase.send(SendMessageCommand(room.id, sender, text))

    private fun reply(room: Room, sender: UUID, text: String, to: Long) = sendMessageUseCase.send(SendMessageCommand(room.id, sender, text, replyToSeq = to))

    private fun list(room: Room, member: UUID, cursor: MessageCursor = MessageCursor.Before(null), size: Int = 50) = readMessagesUseCase.list(ListMessagesQuery(room.id, member, cursor, size))

    private fun texts(room: Room, member: UUID, cursor: MessageCursor = MessageCursor.Before(null)) = list(room, member, cursor).messages.map { it.message.text }

    private fun search(room: Room, member: UUID, text: String, before: Long? = null, size: Int = 20) = readMessagesUseCase.search(SearchMessagesQuery(room.id, member, text, before, size))

    private fun MessageListResult.texts() = messages.map { it.message.text }

    private fun MessageListResult.seqs() = messages.map { it.message.seq }

    private fun get(roomId: UUID, member: UUID, query: String): Int = mockMvc.get("/api/rooms/$roomId/messages$query") { with(login(member)) }.andReturn().response.status

    private fun post(roomId: UUID, member: UUID, json: String, path: String = ""): Int = mockMvc.post("/api/rooms/$roomId/messages$path") {
        with(login(member))
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = json
    }.andReturn().response.status

    private fun delete(roomId: UUID, member: UUID, seq: Long): Int = mockMvc.delete("/api/rooms/$roomId/messages/$seq") {
        with(login(member))
        with(csrf())
    }.andReturn().response.status

    private fun markRead(roomId: UUID, member: UUID, seq: Long): Int = mockMvc.put("/api/rooms/$roomId/messages/read") {
        with(login(member))
        with(csrf())
        contentType = MediaType.APPLICATION_JSON
        content = """{"seq":$seq}"""
    }.andReturn().response.status

    private fun login(memberId: UUID) = authentication(UsernamePasswordAuthenticationToken.authenticated(memberId, null, emptyList()))

    private companion object {
        const val SENDERS = 4
    }
}
