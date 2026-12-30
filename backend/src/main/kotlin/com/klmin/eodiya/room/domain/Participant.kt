package com.klmin.eodiya.room.domain

import java.time.Instant
import java.util.UUID

data class Participant(val memberId: UUID, val joinedAt: Instant)
