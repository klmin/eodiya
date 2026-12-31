package com.klmin.eodiya.chat.application.service

import com.klmin.eodiya.chat.application.MessageNotFoundException
import com.klmin.eodiya.chat.application.port.`in`.MessageResult
import com.klmin.eodiya.chat.application.port.`in`.NoticeUseCase
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.chat.application.port.out.NoticePort
import com.klmin.eodiya.room.application.port.`in`.MessageSequenceUseCase
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class NoticeService(
    private val messageSequenceUseCase: MessageSequenceUseCase,
    private val readMessagesUseCase: ReadMessagesUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    private val noticePort: NoticePort,
) : NoticeUseCase {

    // 걸린 번호와 그 메시지를 볼 수 있는지를 한 시점에서 읽는다
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun getNotice(roomId: UUID, memberId: UUID): MessageResult? {
        messageSequenceUseCase.getRange(roomId, memberId)
        return noticePort.find(roomId)?.let { findShown(roomId, it, memberId) }
    }

    // 방을 먼저 잠가, 겹친 지우기와 나가기를 기다리게 한다
    @Transactional
    override fun pin(roomId: UUID, seq: Long, memberId: UUID) {
        messageSequenceUseCase.hold(roomId, memberId)
        findShown(roomId, seq, memberId) ?: throw MessageNotFoundException()
        if (noticePort.find(roomId) == seq) return
        noticePort.save(roomId, seq)
        say(roomId, seq, memberId, "📌 공지로 걸었어요.")
    }

    @Transactional
    override fun unpin(roomId: UUID, seq: Long, memberId: UUID) {
        messageSequenceUseCase.hold(roomId, memberId)
        findShown(roomId, seq, memberId) ?: throw MessageNotFoundException()
        if (noticePort.delete(roomId, seq)) say(roomId, seq, memberId, "📌 공지를 내렸어요.")
    }

    private fun findShown(roomId: UUID, seq: Long, memberId: UUID) = readMessagesUseCase.find(roomId, seq, memberId)?.takeUnless { it.blocked || it.message.deleted }

    // 약속처럼 보통의 메시지로 남긴다. 누가 했는지 보이고, 열려 있는 화면은 새 메시지 신호로 공지를 다시 읽는다
    private fun say(roomId: UUID, seq: Long, memberId: UUID, text: String) {
        sendMessageUseCase.send(SendMessageCommand(roomId, memberId, text, replyToSeq = seq))
    }
}
