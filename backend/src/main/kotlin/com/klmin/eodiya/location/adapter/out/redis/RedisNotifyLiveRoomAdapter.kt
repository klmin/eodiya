package com.klmin.eodiya.location.adapter.out.redis

import com.klmin.eodiya.common.config.LIVE_ROOM_CHANNEL
import com.klmin.eodiya.location.application.port.out.NotifyLiveRoomPort
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class RedisNotifyLiveRoomAdapter(private val redis: StringRedisTemplate) : NotifyLiveRoomPort {
    override fun changed(roomId: UUID) {
        redis.convertAndSend(LIVE_ROOM_CHANNEL, roomId.toString())
    }
}
