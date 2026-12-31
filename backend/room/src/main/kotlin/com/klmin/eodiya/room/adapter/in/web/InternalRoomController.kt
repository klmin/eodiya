package com.klmin.eodiya.room.adapter.`in`.web

import com.klmin.eodiya.room.application.port.`in`.GetPresenceUseCase
import com.klmin.eodiya.room.application.port.`in`.ReadResult
import io.swagger.v3.oas.annotations.Hidden
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

/** location 이 위치를 내보낼 때마다 묻는다. 사본으로 판단하면 내보낸 사람에게 위치가 보일 수 있다 (ADR 0012). */
@Hidden
@RestController
class InternalRoomController(private val getPresenceUseCase: GetPresenceUseCase) {

    @GetMapping("/internal/rooms/{roomId}/presence")
    fun presence(@PathVariable roomId: UUID): PresenceResponse = with(getPresenceUseCase.getPresence(roomId)) {
        PresenceResponse(participants.map { PresentResponse(it.memberId, it.joinedAt) }, blocks.map { BlockResponse(it.blockerId, it.blockedId) }, ownerId, roomName, latestMessageSeq, deletedMessageCount, reactionChangeCount, reads)
    }
}

data class PresenceResponse(val participants: List<PresentResponse>, val blocks: List<BlockResponse>, val ownerId: UUID?, val roomName: String, val latestMessageSeq: Long, val deletedMessageCount: Long, val reactionChangeCount: Long, val reads: List<ReadResult>)

data class BlockResponse(val blockerId: UUID, val blockedId: UUID)

/** 나갔다 다시 들어오면 joinedAt 이 바뀐다. 그 전에 켠 공유는 이 참여의 것이 아니다. */
data class PresentResponse(val memberId: UUID, val joinedAt: Instant)
