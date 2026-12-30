package com.klmin.eodiya.location.adapter.`in`.event

import com.klmin.eodiya.chat.domain.MessageSent
import com.klmin.eodiya.location.application.port.`in`.HandleRoomChangeUseCase
import com.klmin.eodiya.room.domain.RoomJoined
import com.klmin.eodiya.room.domain.RoomLeft
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

@Component
class RoomEventListener(private val handleRoomChangeUseCase: HandleRoomChangeUseCase) {

    // 참여가 확정되기 전에 끈다. 끄지 못하면 참여도 실패해서, 예전 공유가 켜진 채로 들어오는 일이 없다
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    fun beforeJoin(event: RoomJoined) = handleRoomChangeUseCase.joining(event.roomId, event.memberId)

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun afterJoin(event: RoomJoined) = handleRoomChangeUseCase.changed(event.roomId)

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun afterMessage(event: MessageSent) = handleRoomChangeUseCase.changed(event.roomId)

    // 나간 것이 확정된 뒤에 지우고 남은 사람에게 알린다
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun afterLeave(event: RoomLeft) = handleRoomChangeUseCase.left(event.roomId, event.memberIds)
}
