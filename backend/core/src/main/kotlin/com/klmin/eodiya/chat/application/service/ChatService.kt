package com.klmin.eodiya.chat.application.service

import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.MessageListResult
import com.klmin.eodiya.chat.application.port.`in`.MessageResult
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.chat.application.port.out.ChatMessagePort
import com.klmin.eodiya.chat.application.port.out.PublishMessagePort
import com.klmin.eodiya.chat.domain.ChatMessage
import com.klmin.eodiya.chat.domain.MessageSent
import com.klmin.eodiya.common.id.newId
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.room.application.port.`in`.MessageSequenceUseCase
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
@Transactional(readOnly = true)
class ChatService(
    private val messageSequenceUseCase: MessageSequenceUseCase,
    private val getMembersUseCase: GetMembersUseCase,
    private val chatMessagePort: ChatMessagePort,
    private val publishMessagePort: PublishMessagePort,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : SendMessageUseCase,
    ReadMessagesUseCase {

    @Transactional
    override fun send(command: SendMessageCommand): MessageResult {
        val next = messageSequenceUseCase.next(command.roomId, command.senderId)
        val message = ChatMessage.send(newId(), command.roomId, next.seq, command.senderId, command.text, clock.instant())
        chatMessagePort.save(message)
        val nickname = getMembersUseCase.getMember(command.senderId).nickname
        publishMessagePort.publish(message, next.roomName, nickname, next.recipientIds)
        events.publishEvent(MessageSent(command.roomId))
        return MessageResult(message, nickname)
    }

    // 참여자인지 본 뒤에 나갔다면, 그 뒤의 메시지는 읽히지 않아야 한다
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun list(query: ListMessagesQuery): MessageListResult = with(query) {
        val joinedSeq = messageSequenceUseCase.getJoinedSeq(roomId, memberId)
        // 한 개 더 읽어서 다음 페이지가 있는지 본다
        val found = when (cursor) {
            is MessageCursor.Before -> chatMessagePort.findBefore(roomId, cursor.seq, joinedSeq, size + 1)
            is MessageCursor.After -> chatMessagePort.findAfter(roomId, maxOf(cursor.seq, joinedSeq), size + 1)
        }
        val page = found.take(size)
        MessageListResult(page.sortedBy { it.seq }.withNicknames(), page.lastOrNull()?.seq?.takeIf { found.size > size })
    }

    override fun getLatestSeq(roomId: UUID): Long = chatMessagePort.findLatestSeq(roomId) ?: 0

    @Transactional
    override fun markRead(roomId: UUID, memberId: UUID, seq: Long) = messageSequenceUseCase.markRead(roomId, memberId, seq)

    // 방을 나간 사람의 메시지도 남으므로 참여자 목록이 아니라 회원에서 이름을 찾는다
    private fun List<ChatMessage>.withNicknames(): List<MessageResult> {
        val nicknames = getMembersUseCase.getMembers(map { it.senderId }.toSet()).associate { it.id to it.nickname }
        return map { MessageResult(it, nicknames.getValue(it.senderId)) }
    }
}
