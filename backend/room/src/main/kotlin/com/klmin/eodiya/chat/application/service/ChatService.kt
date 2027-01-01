package com.klmin.eodiya.chat.application.service

import com.klmin.eodiya.block.application.port.`in`.GetBlocksUseCase
import com.klmin.eodiya.chat.application.MessageNotFoundException
import com.klmin.eodiya.chat.application.port.`in`.ChatListResult
import com.klmin.eodiya.chat.application.port.`in`.ChatSummaryResult
import com.klmin.eodiya.chat.application.port.`in`.DeleteMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.EditMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.EditMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.ListChatsUseCase
import com.klmin.eodiya.chat.application.port.`in`.ListMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.ListPhotosQuery
import com.klmin.eodiya.chat.application.port.`in`.MessageCursor
import com.klmin.eodiya.chat.application.port.`in`.MessageListResult
import com.klmin.eodiya.chat.application.port.`in`.MessageResult
import com.klmin.eodiya.chat.application.port.`in`.ReactionResult
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.RemoveMessageUseCase
import com.klmin.eodiya.chat.application.port.`in`.SearchMessagesQuery
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.chat.application.port.out.ChatMessagePort
import com.klmin.eodiya.chat.application.port.out.NoticePort
import com.klmin.eodiya.chat.application.port.out.PhotoTrashPort
import com.klmin.eodiya.chat.application.port.out.PublishMessagePort
import com.klmin.eodiya.chat.application.port.out.ReactionPort
import com.klmin.eodiya.chat.domain.ChatMessage
import com.klmin.eodiya.chat.domain.Reaction
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.common.id.newId
import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ListMyRoomsQuery
import com.klmin.eodiya.room.application.port.`in`.MessageSequenceUseCase
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
@Transactional(readOnly = true)
class ChatService(
    private val messageSequenceUseCase: MessageSequenceUseCase,
    private val getRoomUseCase: GetRoomUseCase,
    private val getMembersUseCase: GetMembersUseCase,
    private val getBlocksUseCase: GetBlocksUseCase,
    private val chatMessagePort: ChatMessagePort,
    private val publishMessagePort: PublishMessagePort,
    private val photoTrashPort: PhotoTrashPort,
    private val noticePort: NoticePort,
    private val reactionPort: ReactionPort,
    private val clock: Clock,
) : SendMessageUseCase,
    DeleteMessageUseCase,
    RemoveMessageUseCase,
    EditMessageUseCase,
    ReadMessagesUseCase,
    ListChatsUseCase {

    @Transactional
    override fun send(command: SendMessageCommand): MessageResult {
        command.requestId?.let { findSent(command.roomId, command.senderId, it) }?.let { return it }
        val next = messageSequenceUseCase.next(command.roomId, command.senderId, command.automatic)
        val replyTo = command.replyToSeq?.let { findVisible(command.roomId, it, next.joinedSeq) }
        val message = ChatMessage.send(newId(), command.roomId, next.seq, command.senderId, command.text, clock.instant(), command.photoId, replyTo?.seq, command.requestId)
        // 너무 늦어 이미 지웠으면 없는 사진을 가리키지 않게 보내지 않는다
        message.photoId?.let { if (!photoTrashPort.remove(it)) throw UnavailableException("사진을 보내지 못했습니다. 다시 시도해 주세요.", "photo expired") }
        chatMessagePort.save(message)
        val nicknames = getMembersUseCase.getNicknames(next.otherIds + command.senderId)
        val nickname = nicknames.getValue(command.senderId)
        // 차단한 사람에게는 알림이 가지 않게 뺀다. 부른 것은 방의 알림을 끈 사람에게도 간다
        val blockerIds = getBlocksUseCase.getBlockersOf(command.senderId, next.otherIds)
        val mentionedIds = message.mentioned(nicknames) - blockerIds - command.senderId
        publishMessagePort.publish(message, next.roomName, nickname, next.recipientIds - blockerIds, mentionedIds)
        return MessageResult(message, nickname, replyTo = replyTo?.let { listOf(it).shownTo(command.senderId).single() })
    }

    // 방을 잠근 뒤에 찾는다. 앞의 요청이 아직 저장하는 중이면 끝날 때까지 기다린다
    private fun findSent(roomId: UUID, senderId: UUID, requestId: UUID): MessageResult? {
        val joinedSeq = messageSequenceUseCase.hold(roomId, senderId).joinedSeq
        val sent = chatMessagePort.findRequested(roomId, senderId, requestId) ?: return null
        // 나갔다 다시 들어왔으면 내가 보낸 것도 보이지 않는다
        if (sent.seq <= joinedSeq) throw MessageNotFoundException()
        return listOf(sent).withReplies(roomId, senderId, joinedSeq).single()
    }

    // 방을 먼저 잠근다. 보내기와 방 없애기도 방, 메시지 순서로 잠근다
    @Transactional
    override fun delete(roomId: UUID, seq: Long, requesterId: UUID) {
        val joinedSeq = messageSequenceUseCase.hold(roomId, requesterId).joinedSeq
        val message = findVisible(roomId, seq, joinedSeq)
        erase(message, message.delete(requesterId))
    }

    @Transactional
    override fun remove(roomId: UUID, seq: Long) {
        messageSequenceUseCase.hold(roomId)
        val message = chatMessagePort.find(roomId, seq) ?: throw MessageNotFoundException()
        erase(message, message.remove())
        log.info("message removed by operator: roomId={}, seq={}", roomId, seq)
    }

    private fun erase(message: ChatMessage, deleted: ChatMessage) {
        if (deleted === message) return
        val (roomId, seq) = message.roomId to message.seq
        chatMessagePort.update(deleted)
        noticePort.delete(roomId, seq)
        reactionPort.deleteAll(roomId, seq)
        message.photoId?.let { photoTrashPort.put(it, clock.instant()) }
        messageSequenceUseCase.countDeleted(roomId)
        publishMessagePort.publishDeleted(deleted)
    }

    // 지우기처럼 방을 먼저 잠근다. 겹친 지우기가 끝난 뒤에 되살리지 않는다
    @Transactional
    override fun edit(command: EditMessageCommand): MessageResult = with(command) {
        val joinedSeq = messageSequenceUseCase.hold(roomId, requesterId).joinedSeq
        val message = findVisible(roomId, seq, joinedSeq).takeUnless { it.deleted } ?: throw MessageNotFoundException()
        val edited = message.edit(requesterId, text, clock.instant())
        if (edited !== message) {
            chatMessagePort.update(edited)
            messageSequenceUseCase.countMessageChange(roomId)
            publishMessagePort.publishChanged(roomId)
        }
        listOf(edited).withReplies(roomId, requesterId, joinedSeq).single()
    }

    // 참여자인지 본 뒤에 나갔다면, 그 뒤의 메시지는 읽히지 않아야 한다
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun list(query: ListMessagesQuery): MessageListResult = with(query) {
        val (joinedSeq, deletedMessageCount, reactionChangeCount) = messageSequenceUseCase.getRange(roomId, memberId)
        // 한 개 더 읽어서 다음 페이지가 있는지 본다
        val found = when (cursor) {
            is MessageCursor.Before -> chatMessagePort.findBefore(roomId, cursor.seq, joinedSeq, size + 1)
            is MessageCursor.After -> chatMessagePort.findAfter(roomId, maxOf(cursor.seq, joinedSeq), size + 1)
        }
        val page = found.take(size)
        MessageListResult(page.sortedBy { it.seq }.withReplies(roomId, memberId, joinedSeq), page.lastOrNull()?.seq?.takeIf { found.size > size }, deletedMessageCount, reactionChangeCount)
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun find(roomId: UUID, seq: Long, memberId: UUID): MessageResult? {
        // 번호는 1부터다
        if (seq <= 0) return null
        return list(ListMessagesQuery(roomId, memberId, MessageCursor.After(seq - 1), size = 1)).messages.singleOrNull()?.takeIf { it.message.seq == seq }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun search(query: SearchMessagesQuery): MessageListResult = with(query) {
        // PostgreSQL 은 NUL 문자를 받지 못한다
        val term = text.replace("\u0000", "").trim().ifEmpty { throw DomainValidationException("찾을 말을 입력해 주세요.") }
        listVisible(roomId, memberId, size) { blockedIds, joinedSeq, limit -> chatMessagePort.search(roomId, term, blockedIds, before, joinedSeq, limit) }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun listPhotos(query: ListPhotosQuery): MessageListResult = with(query) {
        listVisible(roomId, memberId, size) { blockedIds, joinedSeq, limit -> chatMessagePort.findPhotos(roomId, blockedIds, before, joinedSeq, limit) }
    }

    private fun listVisible(roomId: UUID, memberId: UUID, size: Int, find: (blockedIds: Set<UUID>, joinedSeq: Long, limit: Int) -> List<ChatMessage>): MessageListResult {
        val (joinedSeq, deletedMessageCount, reactionChangeCount) = messageSequenceUseCase.getRange(roomId, memberId)
        val found = find(getBlocksUseCase.getBlockedBy(memberId), joinedSeq, size + 1)
        val page = found.take(size)
        return MessageListResult(page.sortedBy { it.seq }.shownWithReactions(memberId), page.lastOrNull()?.seq?.takeIf { found.size > size }, deletedMessageCount, reactionChangeCount)
    }

    // 방과 메시지를 한 시점에서 읽어, 안 읽은 수와 마지막 메시지가 어긋나지 않게 한다
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun listChats(query: ListMyRoomsQuery): ChatListResult {
        val (rooms, nextCursor) = getRoomUseCase.listMyRooms(query)
        val lastSeqs = rooms.mapNotNull { (room) -> room.lastVisibleSeq(query.memberId)?.let { room.id to it } }.toMap()
        val lastMessages = chatMessagePort.findEach(lastSeqs).shownTo(query.memberId).associateBy { it.message.roomId }
        return ChatListResult(rooms.map { ChatSummaryResult(it, lastMessages[it.room.id]) }, nextCursor)
    }

    @Transactional
    override fun markRead(roomId: UUID, memberId: UUID, seq: Long) {
        if (messageSequenceUseCase.markRead(roomId, memberId, seq)) publishMessagePort.publishRead(roomId)
    }

    private fun findVisible(roomId: UUID, seq: Long, joinedSeq: Long): ChatMessage = chatMessagePort.find(roomId, seq)?.takeIf { seq > joinedSeq } ?: throw MessageNotFoundException()

    // 답장이 가리키는 메시지도 직접 읽을 때와 똑같이 거른다. 들어오기 전의 것은 붙이지 않는다
    private fun List<ChatMessage>.withReplies(roomId: UUID, viewerId: UUID, joinedSeq: Long): List<MessageResult> {
        val replyToSeqs = mapNotNull { it.replyToSeq }.filter { it > joinedSeq }.toSet()
        val shown = (this + chatMessagePort.findAll(roomId, replyToSeqs)).distinctBy { it.seq }.shownWithReactions(viewerId).associateBy { it.message.seq }
        return map { message -> shown.getValue(message.seq).copy(replyTo = message.replyToSeq?.let(shown::get)) }
    }

    /** 한 방의 메시지들. */
    private fun List<ChatMessage>.shownWithReactions(viewerId: UUID): List<MessageResult> = if (isEmpty()) emptyList() else shownTo(viewerId, reactionPort.findAll(first().roomId, map { it.seq }))

    // 방을 나간 사람의 메시지와 반응도 남으므로 참여자 목록이 아니라 회원에서 이름을 찾는다
    private fun List<ChatMessage>.shownTo(viewerId: UUID, reactions: Map<Long, Map<UUID, Reaction>> = emptyMap()): List<MessageResult> {
        val memberIds = map { it.senderId }.toSet() + reactions.values.flatMap { it.keys }
        val nicknames = getMembersUseCase.getNicknames(memberIds)
        val blockedIds = getBlocksUseCase.getBlockedBy(viewerId, memberIds)
        return map { message ->
            // 차단한 사람의 반응은 있다는 것도 보이지 않는다
            val shown = reactions[message.seq].orEmpty().filterKeys { it !in blockedIds }.entries.groupBy({ it.value }, { it.key })
            val results = shown.toSortedMap().map { (reaction, ids) -> ReactionResult(reaction, ids.map(nicknames::getValue).sorted(), viewerId in ids) }
            MessageResult(message, nicknames.getValue(message.senderId), message.senderId in blockedIds, reactions = results)
        }
    }

    private companion object {
        private val log = LoggerFactory.getLogger(ChatService::class.java)
    }
}
