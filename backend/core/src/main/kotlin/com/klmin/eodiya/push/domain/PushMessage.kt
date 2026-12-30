package com.klmin.eodiya.push.domain

import java.util.UUID

/** 기기에 띄울 알림. 같은 방의 알림은 하나로 합쳐진다. */
data class PushMessage(val roomId: UUID, val title: String, val body: String) {
    override fun toString() = "PushMessage(****)"
}
