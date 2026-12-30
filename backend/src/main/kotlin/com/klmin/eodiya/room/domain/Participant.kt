package com.klmin.eodiya.room.domain

import java.time.Instant
import java.util.UUID

/** joinedSeq 는 들어올 때 방의 마지막 메시지 번호다. 그 뒤의 메시지만 볼 수 있다. */
data class Participant(val memberId: UUID, val joinedAt: Instant, val joinedSeq: Long)
