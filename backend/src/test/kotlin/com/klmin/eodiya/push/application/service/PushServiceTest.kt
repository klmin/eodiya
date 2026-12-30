package com.klmin.eodiya.push.application.service

import com.klmin.eodiya.chat.domain.MessageSent
import com.klmin.eodiya.push.application.port.out.PushSubscriptionPort
import com.klmin.eodiya.push.application.port.out.SendPushPort
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.RoomDetailResult
import com.klmin.eodiya.room.domain.Room
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class PushServiceTest {

    // 메시지를 저장한 뒤 알림을 보내기 전에 들어온 사람은 그 메시지를 볼 수 없다
    @Test
    fun doesNotNotifyThoseWhoJoinedAfterTheMessage() {
        val sender = UUID.randomUUID()
        val before = UUID.randomUUID()
        val after = UUID.randomUUID()
        val room = Room.open(UUID.randomUUID(), "가족", sender, Instant.EPOCH).join(before, Instant.EPOCH).nextMessage().join(after, Instant.EPOCH)
        val rooms = mockk<GetRoomUseCase> { every { getRoom(room.id, sender) } returns RoomDetailResult(room, mapOf(sender to "민")) }
        val subscriptions = mockk<PushSubscriptionPort> { every { findByMember(any()) } returns emptyMap() }
        val service = PushService(rooms, subscriptions, mockk<SendPushPort> { every { publicKey } returns "key" })

        service.messageSent(MessageSent(room.id, room.lastMessageSeq, sender, "들어오기 전"))

        verify(exactly = 1) { subscriptions.findByMember(before) }
        verify(exactly = 0) { subscriptions.findByMember(after) }
        verify(exactly = 0) { subscriptions.findByMember(sender) }
    }
}
