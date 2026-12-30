package com.klmin.eodiya.chat.application.service

import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.MessageListResult
import com.klmin.eodiya.chat.application.port.`in`.MessageResult
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.chat.application.port.out.ChatMessagePort
import com.klmin.eodiya.chat.domain.ChatMessage
import com.klmin.eodiya.chat.domain.MessageSent
import com.klmin.eodiya.common.id.newId
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.room.application.port.`in`.CheckParticipationUseCase
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
@Transactional(readOnly = true)
class ChatService(
    private val checkParticipationUseCase: CheckParticipationUseCase,
    private val getMembersUseCase: GetMembersUseCase,
    private val chatMessagePort: ChatMessagePort,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) : SendMessageUseCase,
    ReadMessagesUseCase {

    @Transactional
    override fun send(command: SendMessageCommand): MessageResult {
        // 잠근 뒤에 번호를 매겨야 먼저 보이는 메시지의 번호가 항상 작다. 읽는 쪽이 번호로 이어 읽어도 빠뜨리지 않는다
        checkParticipationUseCase.lockAsParticipant(command.roomId, command.senderId)
        val seq = (chatMessagePort.findLatestSeq(command.roomId) ?: 0) + 1
        val message = ChatMessage.send(newId(), command.roomId, seq, command.senderId, command.text, clock.instant())
        chatMessagePort.save(message)
        events.publishEvent(MessageSent(command.roomId))
        return MessageResult(message, getMembersUseCase.getMember(command.senderId).nickname)
    }

    override fun list(query: ListMessagesQuery): MessageListResult = with(query) {
        val since = checkParticipationUseCase.requireParticipant(roomId, memberId).joinedAt
        // 한 개 더 읽어서 다음 페이지가 있는지 본다
        val found = when (cursor) {
            is MessageCursor.Before -> chatMessagePort.findBefore(roomId, cursor.seq, since, size + 1)
            is MessageCursor.After -> chatMessagePort.findAfter(roomId, cursor.seq, since, size + 1)
        }
        val page = found.take(size)
        MessageListResult(page.sortedBy { it.seq }.withNicknames(), page.lastOrNull()?.seq?.takeIf { found.size > size })
    }

    override fun getLatestSeq(roomId: UUID): Long = chatMessagePort.findLatestSeq(roomId) ?: 0

    // 방을 나간 사람의 메시지도 남으므로 참여자 목록이 아니라 회원에서 이름을 찾는다
    private fun List<ChatMessage>.withNicknames(): List<MessageResult> {
        val nicknames = getMembersUseCase.getMembers(map { it.senderId }.toSet()).associate { it.id to it.nickname }
        return map { MessageResult(it, nicknames.getValue(it.senderId)) }
    }
}
