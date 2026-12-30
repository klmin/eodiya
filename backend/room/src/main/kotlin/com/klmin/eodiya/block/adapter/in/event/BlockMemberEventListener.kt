package com.klmin.eodiya.block.adapter.`in`.event

import com.klmin.eodiya.block.application.port.`in`.ManageBlocksUseCase
import com.klmin.eodiya.member.domain.MemberWithdrawn
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class BlockMemberEventListener(private val manageBlocksUseCase: ManageBlocksUseCase) {

    @EventListener
    fun onWithdrawn(event: MemberWithdrawn) = manageBlocksUseCase.forget(event.memberId)
}
