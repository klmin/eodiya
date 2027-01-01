package com.klmin.eodiya.room.adapter.`in`.event

import com.klmin.eodiya.member.domain.MemberWithdrawn
import com.klmin.eodiya.room.application.port.`in`.LeaveRoomUseCase
import com.klmin.eodiya.room.application.port.`in`.ReadReceiptsUseCase
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class MemberEventListener(private val leaveRoomUseCase: LeaveRoomUseCase, private val readReceiptsUseCase: ReadReceiptsUseCase) {

    // 사본을 탈퇴로 바꾸는 것과 한 트랜잭션에서 나간다. 탈퇴한 사람이 방에 남는 일이 없다
    @EventListener
    fun onWithdrawn(event: MemberWithdrawn) {
        leaveRoomUseCase.leaveAll(event.memberId)
        readReceiptsUseCase.forget(event.memberId)
    }
}
