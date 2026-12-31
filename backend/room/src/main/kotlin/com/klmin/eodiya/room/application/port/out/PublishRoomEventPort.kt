package com.klmin.eodiya.room.application.port.out

import com.klmin.eodiya.room.domain.Participant
import java.util.UUID

/** 방을 바꾸는 트랜잭션 안에서 부른다. */
interface PublishRoomEventPort {
    /** 처음 들어온 경우에만 부른다. 이미 참여 중인 사람이 링크를 다시 누른 것은 알리지 않는다. */
    fun joined(roomId: UUID, memberId: UUID)

    /** participants 는 이 방에서 빠진 사람. 방이 없어지면 모두가 들어간다. */
    fun left(roomId: UUID, participants: List<Participant>)

    fun renamed(roomId: UUID)

    fun ownerChanged(roomId: UUID)

    /** 참여자는 그대로인데 서로 볼 수 있는 것이 바뀌었다. */
    fun visibilityChanged(roomId: UUID)
}
