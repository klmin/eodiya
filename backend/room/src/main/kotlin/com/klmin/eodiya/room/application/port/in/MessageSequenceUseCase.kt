package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

/** 방의 메시지 번호. 참여자가 아니면 RoomNotFoundException. */
interface MessageSequenceUseCase {
    fun getRange(roomId: UUID, memberId: UUID): MessageRangeResult

    /** getRange 와 같고, 부르는 쪽 트랜잭션이 끝날 때까지 방을 잠근다. */
    fun hold(roomId: UUID, memberId: UUID): MessageRangeResult

    /** 참여자인지 보지 않고 방을 잠근다. 사람이 시키지 않은 일과 운영자의 일에만 쓴다. */
    fun hold(roomId: UUID)

    /** 메시지 하나를 지웠다고 센다. hold 로 잠근 방에만 부른다. */
    fun countDeleted(roomId: UUID)

    /** 메시지 하나의 반응이나 글이 바뀌었다고 센다. hold 로 잠근 방에만 부른다. */
    fun countMessageChange(roomId: UUID)

    /**
     * 다음 번호를 매긴다. 부르는 쪽 트랜잭션이 끝날 때까지 방을 잠그므로 번호 순서와 커밋 순서가 같고,
     * 들어오기·나가기·방 없애기와 겹치지 않는다. 보낸 사람은 자기 메시지까지 읽은 것으로 본다.
     * automatic 이면 읽은 것으로 보지 않고, 보낸 사람도 알림을 받을 사람에 넣는다.
     */
    fun next(roomId: UUID, memberId: UUID, automatic: Boolean = false): NextMessageResult

    /** 이 번호까지 읽었다. 남에게 보일 것이 바뀌었으면 true. 더 뒤를 이미 읽었으면 그대로 두고, 읽음 표시를 껐으면 적기만 하고 false. */
    fun markRead(roomId: UUID, memberId: UUID, seq: Long): Boolean
}

/** joinedSeq 뒤의 메시지만 이 참여자에게 보인다. deletedMessageCount 는 방에서 지금까지 지운 수, reactionChangeCount 는 반응이나 글이 바뀐 횟수다. */
data class MessageRangeResult(val joinedSeq: Long, val deletedMessageCount: Long, val reactionChangeCount: Long)

/** joinedSeq 는 보낸 사람이 들어온 때의 번호다. otherIds 는 보낸 사람을 뺀 참여자이고, recipientIds 는 알림을 받을 사람으로, 이 방의 알림을 끈 사람은 빠진다. */
data class NextMessageResult(val seq: Long, val joinedSeq: Long, val roomName: String, val otherIds: List<UUID>, val recipientIds: List<UUID>)
