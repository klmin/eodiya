package com.klmin.eodiya.room.application.port.`in`

import java.util.UUID

/** 방의 메시지 번호. 참여자가 아니면 RoomNotFoundException. */
interface MessageSequenceUseCase {
    /** 이 번호 뒤의 메시지만 이 참여자에게 보인다. */
    fun getJoinedSeq(roomId: UUID, memberId: UUID): Long

    /**
     * 다음 번호를 매긴다. 부르는 쪽 트랜잭션이 끝날 때까지 방을 잠그므로 번호 순서와 커밋 순서가 같고,
     * 들어오기·나가기·방 없애기와 겹치지 않는다.
     */
    fun nextSeq(roomId: UUID, memberId: UUID): Long
}
