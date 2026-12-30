package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.MemberCopy
import java.util.UUID

interface MemberCopyPort {
    /** 탈퇴한 회원이면 바꾸지 않는다. */
    fun save(id: UUID, nickname: String)

    fun saveIfAbsent(id: UUID, nickname: String)

    /** 트랜잭션이 끝날 때까지 이 회원의 참여를 막는다. */
    fun saveWithdrawn(id: UUID)

    /** 트랜잭션이 끝날 때까지 바뀌지 않게 하고 읽는다. */
    fun findForShare(id: UUID): MemberCopy?

    fun findNicknames(ids: Collection<UUID>): Map<UUID, String>
}
