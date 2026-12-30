package com.klmin.eodiya.room.adapter.`in`.event

import com.klmin.eodiya.block.domain.BlockChanged
import com.klmin.eodiya.room.application.port.`in`.RefreshRoomsUseCase
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class BlockEventListener(private val refreshRoomsUseCase: RefreshRoomsUseCase) {

    // 이미 보이던 위치가 상대의 화면에서 바로 사라지게 한다
    @EventListener
    fun onChanged(event: BlockChanged) = refreshRoomsUseCase.refreshShared(event.block.blockerId, event.block.blockedId)
}
