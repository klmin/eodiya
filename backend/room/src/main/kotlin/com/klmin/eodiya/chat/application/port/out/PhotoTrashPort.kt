package com.klmin.eodiya.chat.application.port.out

import java.time.Instant
import java.util.UUID

/** 저장소에서 지울 사진의 목록. 데이터베이스와 저장소를 한 트랜잭션에 묶을 수 없어, 지울 것을 먼저 적고 될 때까지 지운다. */
interface PhotoTrashPort {
    /** 트랜잭션 밖에서 부르면 바로 확정된다. 안에서 부르면 함께 확정된다. */
    fun put(photoId: UUID, deleteAfter: Instant)

    /** 방의 사진 모두. 메시지가 지워지기 전에 부른다. */
    fun putAllOf(roomId: UUID, deleteAfter: Instant)

    /** 목록에 없었으면 false. */
    fun remove(photoId: UUID): Boolean

    /** 지울 때가 된 것 하나를 잠그고 읽는다. 다른 서버가 잡은 것은 건너뛴다. */
    fun findNextForUpdate(now: Instant): UUID?
}
