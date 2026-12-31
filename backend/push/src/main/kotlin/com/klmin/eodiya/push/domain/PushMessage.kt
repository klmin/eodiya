package com.klmin.eodiya.push.domain

import java.time.Duration
import java.util.UUID

/** 기기에 띄울 알림. 주제가 같은 알림은 하나로 합쳐진다. */
data class PushMessage(
    val roomId: UUID,
    val title: String,
    val body: String,
    /** 기기가 꺼져 있었으면 이만큼까지만 뒤늦게 띄운다. */
    val validFor: Duration = Duration.ofDays(1),
    /** 같은 것끼리는 기기에 마지막 하나만 남는다. */
    val topic: UUID = roomId,
) {
    override fun toString() = "PushMessage(****)"
}
