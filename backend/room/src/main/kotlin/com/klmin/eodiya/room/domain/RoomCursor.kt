package com.klmin.eodiya.room.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** 방 목록을 어디까지 읽었는지. 최근에 대화한 순서이고, 시각이 같으면 나중에 만든 방이 먼저다. */
data class RoomCursor(val lastActiveAt: Instant, val roomId: UUID) {

    /** 밖에 내주는 모양. DB 가 담는 마이크로초까지 그대로 담는다. */
    override fun toString() = "${ChronoUnit.MICROS.between(Instant.EPOCH, lastActiveAt)}_$roomId"

    companion object {
        /** 가장 앞. 어떤 방보다도 최근이다. */
        val START = RoomCursor(Instant.parse("9999-12-31T00:00:00Z"), UUID(0, 0))
        private val FORMAT = Regex("""(\d{1,17})_([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})""")

        fun parse(value: String): RoomCursor {
            val (micros, roomId) = FORMAT.matchEntire(value)?.destructured ?: throw DomainValidationException("cursor 가 올바르지 않습니다.")
            return RoomCursor(Instant.EPOCH.plus(micros.toLong(), ChronoUnit.MICROS), UUID.fromString(roomId))
        }
    }
}
