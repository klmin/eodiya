package com.klmin.eodiya.chat.application.service

import com.klmin.eodiya.chat.application.MessageNotFoundException
import com.klmin.eodiya.chat.application.port.`in`.MessageResult
import com.klmin.eodiya.chat.application.port.`in`.ReactUseCase
import com.klmin.eodiya.chat.application.port.`in`.ReadMessagesUseCase
import com.klmin.eodiya.chat.application.port.out.PublishMessagePort
import com.klmin.eodiya.chat.application.port.out.ReactionPort
import com.klmin.eodiya.chat.domain.Reaction
import com.klmin.eodiya.room.application.port.`in`.MessageSequenceUseCase
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ReactionService(
    private val messageSequenceUseCase: MessageSequenceUseCase,
    private val readMessagesUseCase: ReadMessagesUseCase,
    private val reactionPort: ReactionPort,
    private val publishMessagePort: PublishMessagePort,
) : ReactUseCase {

    // 방을 먼저 잠가, 겹친 지우기와 나가기를 기다리게 한다
    @Transactional
    override fun react(roomId: UUID, seq: Long, memberId: UUID, reaction: Reaction?): MessageResult {
        messageSequenceUseCase.hold(roomId, memberId)
        val message = findShown(roomId, seq, memberId)
        val changed = if (reaction == null) reactionPort.delete(roomId, seq, memberId) else reactionPort.save(roomId, seq, memberId, reaction)
        if (!changed) return message
        messageSequenceUseCase.countReactionChange(roomId)
        publishMessagePort.publishReactionsChanged(roomId)
        return findShown(roomId, seq, memberId)
    }

    private fun findShown(roomId: UUID, seq: Long, memberId: UUID) = readMessagesUseCase.find(roomId, seq, memberId)?.takeUnless { it.hidden } ?: throw MessageNotFoundException()
}
