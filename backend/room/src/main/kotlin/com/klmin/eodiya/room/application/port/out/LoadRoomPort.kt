package com.klmin.eodiya.room.application.port.out

import com.klmin.eodiya.room.domain.InviteCode
import com.klmin.eodiya.room.domain.Reminder
import com.klmin.eodiya.room.domain.Room
import com.klmin.eodiya.room.domain.RoomCursor
import java.util.UUID

interface LoadRoomPort {
    fun findById(id: UUID): Room?

    fun findByInviteCode(code: InviteCode): Room?

    /** 바꾸기 위해 읽는다. 트랜잭션이 끝날 때까지 다른 변경(동시 참여 등)을 기다리게 한다. */
    fun findByIdForUpdate(id: UUID): Room?

    fun findByInviteCodeForUpdate(code: InviteCode): Room?

    fun findIdsByMember(memberId: UUID): List<UUID>

    /** 최근에 대화한 순서로 after 의 다음부터. */
    fun findByMember(memberId: UUID, after: RoomCursor, limit: Int): List<Room>

    /** 방마다 이 회원에게만 해당하는 것. 참여자가 아닌 방은 빠진다. */
    fun findStates(memberId: UUID, roomIds: Collection<UUID>): Map<UUID, ParticipantStateResult>

    /** 이 방의 알림을 끈 회원. */
    fun findMutedIds(roomId: UUID): Set<UUID>

    /** 참여자마다 약속을 얼마 전에 알릴지. */
    fun findReminders(roomId: UUID): Map<UUID, Reminder>

    /** 회원마다 어디까지 읽었는지. */
    fun findReadSeqs(roomId: UUID): Map<UUID, Long>
}

/** readSeq 는 어디까지 읽었는지, muted 는 알림을 껐는지, reminder 는 약속을 얼마 전에 알릴지. */
data class ParticipantStateResult(val readSeq: Long, val muted: Boolean, val reminder: Reminder)
