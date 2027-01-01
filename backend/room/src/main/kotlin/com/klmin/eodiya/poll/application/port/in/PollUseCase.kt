package com.klmin.eodiya.poll.application.port.`in`

import com.klmin.eodiya.poll.domain.Poll
import java.time.Instant
import java.util.UUID

/** 방에 있는 사람이면 누구나 열고 고르고 마친다. 참여자가 아니면 RoomNotFoundException. */
interface PollUseCase {
    /** 하고 있거나 마친 지 하루가 안 된 투표. 없으면 null. */
    fun get(roomId: UUID, memberId: UUID): PollResult?

    /** 마친 투표의 결과는 지운다. 이미 하고 있는 투표가 있으면 ConflictException. */
    fun open(command: OpenPollCommand)

    /** 앞서 고른 것을 모두 바꾼다. 비어 있으면 거둔다. 그사이 마쳤거나 마감이 지났으면 ConflictException. */
    fun vote(command: VoteCommand)

    /** 결과를 방에 메시지로 남긴다. 그사이 마쳤으면 그대로 둔다. */
    fun close(roomId: UUID, pollId: UUID, memberId: UUID)

    /**
     * 마감이 지난 투표 하나를 마친다. 결과는 연 사람의 이름으로, 나갔으면 방장의 이름으로 남긴다.
     * 더 없으면 false. 여러 서버가 같이 불러도 한 번만 마친다.
     */
    fun closeNextDue(): Boolean

    /** 더 보여 주지 않을 결과를 지운다. */
    fun forgetOver()

    /** 방이 없어졌다. */
    fun roomClosed(roomId: UUID)
}

/** votes 는 지금 방에 있고 고른 사람마다 고른 것의 자리(0부터). */
data class PollResult(val poll: Poll, val votes: Map<UUID, Set<Int>>)

data class OpenPollCommand(val roomId: UUID, val memberId: UUID, val question: String, val options: List<String>, val closesAt: Instant? = null) {
    override fun toString() = "OpenPollCommand(roomId=$roomId)"
}

data class VoteCommand(val roomId: UUID, val pollId: UUID, val memberId: UUID, val choices: Set<Int>)
