package com.klmin.eodiya.room.application.port.out

import com.klmin.eodiya.room.domain.InviteCode
import com.klmin.eodiya.room.domain.Room
import java.util.UUID

interface LoadRoomPort {
    fun findById(id: UUID): Room?

    fun findByInviteCode(code: InviteCode): Room?

    /** 바꾸기 위해 읽는다. 트랜잭션이 끝날 때까지 다른 변경(동시 참여 등)을 기다리게 한다. */
    fun findByIdForUpdate(id: UUID): Room?

    fun findByInviteCodeForUpdate(code: InviteCode): Room?

    fun findIdsByMember(memberId: UUID): List<UUID>

    fun findByMember(memberId: UUID, before: UUID?, limit: Int): List<Room>

    /** 방마다 이 회원이 어디까지 읽었는지. */
    fun findReadSeqs(memberId: UUID, roomIds: Collection<UUID>): Map<UUID, Long>
}
