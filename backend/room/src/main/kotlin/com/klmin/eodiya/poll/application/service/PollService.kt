package com.klmin.eodiya.poll.application.service

import com.klmin.eodiya.chat.application.port.`in`.SendMessageCommand
import com.klmin.eodiya.chat.application.port.`in`.SendMessageUseCase
import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.id.newId
import com.klmin.eodiya.poll.application.port.`in`.OpenPollCommand
import com.klmin.eodiya.poll.application.port.`in`.PollResult
import com.klmin.eodiya.poll.application.port.`in`.PollUseCase
import com.klmin.eodiya.poll.application.port.`in`.VoteCommand
import com.klmin.eodiya.poll.application.port.out.PollPort
import com.klmin.eodiya.poll.domain.Poll
import com.klmin.eodiya.room.application.port.`in`.GetPresenceUseCase
import com.klmin.eodiya.room.application.port.`in`.GetRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.MessageSequenceUseCase
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

/** 바꿀 때는 방을 먼저 잠가 참여자인지 보고, 겹친 변경과 방 없애기를 기다리게 한다. */
@Service
@Transactional
class PollService(
    private val pollPort: PollPort,
    private val getRoomUseCase: GetRoomUseCase,
    private val messageSequenceUseCase: MessageSequenceUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    private val getPresenceUseCase: GetPresenceUseCase,
    private val clock: Clock,
) : PollUseCase {

    // 참여자인지와 투표, 고른 것을 한 시점에서 읽는다
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    override fun get(roomId: UUID, memberId: UUID): PollResult? {
        val participants = participantsOf(roomId, memberId)
        return pollPort.find(roomId)?.takeUnless { it.isOver(clock.instant()) }?.let { PollResult(it, votesBy(participants, it.id)) }
    }

    override fun open(command: OpenPollCommand) = with(command) {
        messageSequenceUseCase.hold(roomId, memberId)
        if (findOpen(roomId) != null) throw ConflictException("이미 하고 있는 투표가 있어요. 마친 뒤에 새로 열어 주세요.")
        val poll = Poll.open(newId(), roomId, question, options, memberId, closesAt, clock.instant())
        pollPort.delete(roomId)
        pollPort.save(poll)
        say(roomId, memberId, "🗳️ 투표를 열었어요: ${poll.question}")
    }

    override fun vote(command: VoteCommand) = with(command) {
        messageSequenceUseCase.hold(roomId, memberId)
        val poll = findOpen(roomId)?.takeIf { it.id == pollId && !it.isDue(clock.instant()) } ?: throw ConflictException("이미 마친 투표예요.")
        poll.validate(choices)
        pollPort.saveVote(pollId, memberId, choices)
    }

    override fun close(roomId: UUID, pollId: UUID, memberId: UUID) {
        messageSequenceUseCase.hold(roomId, memberId)
        val poll = findOpen(roomId)?.takeIf { it.id == pollId } ?: return
        val votes = votesBy(participantsOf(roomId, memberId), pollId)
        pollPort.save(poll.close(clock.instant()))
        say(roomId, memberId, poll.describeResult(votes.values))
    }

    // 방을 잠그기 전에 찾은 것이라 잠근 뒤에 다시 본다. 그사이 누가 마치고 새로 열었을 수 있다
    override fun closeNextDue(): Boolean {
        val now = clock.instant()
        val roomId = pollPort.findRoomDue(now) ?: return false
        messageSequenceUseCase.hold(roomId)
        val poll = pollPort.find(roomId)?.takeIf { it.isDue(now) } ?: return true
        val (participants, _, ownerId) = getPresenceUseCase.getPresence(roomId)
        val memberIds = participants.map { it.memberId }.toSet()
        val votes = votesBy(memberIds, poll.id)
        pollPort.save(poll.close(now))
        val speakerId = poll.openedBy?.takeIf(memberIds::contains) ?: checkNotNull(ownerId) { "no owner: $roomId" }
        sendMessageUseCase.send(SendMessageCommand(roomId, speakerId, poll.describeResult(votes.values, due = true), automatic = true))
        return true
    }

    override fun forgetOver() = pollPort.deleteClosedBefore(clock.instant() - Poll.KEPT_AFTER_CLOSE)

    override fun roomClosed(roomId: UUID) = pollPort.delete(roomId)

    private fun findOpen(roomId: UUID): Poll? = pollPort.find(roomId)?.takeUnless { it.isClosed }

    private fun participantsOf(roomId: UUID, memberId: UUID): Set<UUID> = getRoomUseCase.getRoom(roomId, memberId).room.participants.map { it.memberId }.toSet()

    private fun votesBy(participants: Set<UUID>, pollId: UUID) = pollPort.findVotes(pollId).filterKeys(participants::contains)

    // 약속처럼 보통의 메시지로 남긴다. 누가 했는지 보이고, 열려 있는 화면은 새 메시지 신호로 투표를 다시 읽는다
    private fun say(roomId: UUID, memberId: UUID, text: String) {
        sendMessageUseCase.send(SendMessageCommand(roomId, memberId, text))
    }
}
