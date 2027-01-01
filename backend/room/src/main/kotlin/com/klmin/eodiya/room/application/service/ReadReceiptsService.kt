package com.klmin.eodiya.room.application.service

import com.klmin.eodiya.member.application.port.`in`.GetMembersUseCase
import com.klmin.eodiya.room.application.port.`in`.ReadReceiptsUseCase
import com.klmin.eodiya.room.application.port.out.LoadRoomPort
import com.klmin.eodiya.room.application.port.out.PublishRoomEventPort
import com.klmin.eodiya.room.application.port.out.ReadReceiptsPort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional
class ReadReceiptsService(
    private val readReceiptsPort: ReadReceiptsPort,
    private val loadRoomPort: LoadRoomPort,
    private val getMembersUseCase: GetMembersUseCase,
    private val events: PublishRoomEventPort,
) : ReadReceiptsUseCase {

    @Transactional(readOnly = true)
    override fun isEnabled(memberId: UUID): Boolean = readReceiptsPort.findOffAmong(listOf(memberId)).isEmpty()

    // 붙잡아 두어, 겹친 탈퇴가 지나간 뒤에 설정이 남지 않게 한다
    override fun setEnabled(memberId: UUID, enabled: Boolean) {
        getMembersUseCase.holdActive(memberId)
        val changed = with(readReceiptsPort) { if (enabled) turnOn(memberId) else turnOff(memberId) }
        if (changed) loadRoomPort.findIdsByMember(memberId).forEach(events::visibilityChanged)
    }

    override fun forget(memberId: UUID) {
        readReceiptsPort.turnOn(memberId)
    }
}
