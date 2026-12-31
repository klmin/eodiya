package com.klmin.eodiya.poll.application.port.`in`

import com.klmin.eodiya.poll.domain.Poll
import java.util.UUID

/** 방에 있는 사람이면 누구나 열고 고르고 마친다. 참여자가 아니면 RoomNotFoundException. */
interface PollUseCase {
    /** 하고 있는 투표가 없으면 null. */
    fun get(roomId: UUID, memberId: UUID): PollResult?

    /** 이미 하고 있는 투표가 있으면 ConflictException. */
    fun open(command: OpenPollCommand)

    /** 앞서 고른 것을 모두 바꾼다. 비어 있으면 거둔다. 그사이 마쳤으면 ConflictException. */
    fun vote(command: VoteCommand)

    /** 결과를 방에 메시지로 남기고 지운다. 그사이 마쳤으면 그대로 둔다. */
    fun close(roomId: UUID, pollId: UUID, memberId: UUID)

    /** 방이 없어졌다. */
    fun roomClosed(roomId: UUID)
}

/** votes 는 지금 방에 있고 고른 사람마다 고른 것의 자리(0부터). */
data class PollResult(val poll: Poll, val votes: Map<UUID, Set<Int>>)

data class OpenPollCommand(val roomId: UUID, val memberId: UUID, val question: String, val options: List<String>) {
    override fun toString() = "OpenPollCommand(roomId=$roomId)"
}

data class VoteCommand(val roomId: UUID, val pollId: UUID, val memberId: UUID, val choices: Set<Int>)
