package com.klmin.eodiya.location.adapter.out.redis

import com.klmin.eodiya.location.application.port.out.LiveLocationPort
import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.LiveLocation
import com.klmin.eodiya.location.domain.LiveParticipant
import com.klmin.eodiya.location.domain.Sharing
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

/**
 * - sharing:{memberId}  해시. 공유를 켠 방 id -> 꺼지는 시각(밀리초, 0 이면 끌 때까지)
 * - location:{memberId} 마지막 위치 하나. 만료 시간이 있고, 켠 방이 없어지면 바로 지운다
 */
@Component
internal class RedisLiveLocationAdapter(private val redis: StringRedisTemplate) : LiveLocationPort {

    override fun startSharing(sharing: Sharing) {
        redis.opsForHash<String, String>()
            .put(sharingKey(sharing.memberId), sharing.roomId.toString(), (sharing.expiresAt?.toEpochMilli() ?: UNTIL_OFF).toString())
    }

    override fun stopSharing(roomId: UUID, memberId: UUID, now: Instant) {
        redis.execute(STOP, keys(memberId), roomId.toString(), now.toEpochMilli().toString())
    }

    override fun findActiveSharings(memberId: UUID, now: Instant): List<Sharing> = redis.opsForHash<String, String>()
        .entries(sharingKey(memberId))
        .map { (roomId, expiresAt) -> toSharing(UUID.fromString(roomId), memberId, expiresAt) }
        .filter { it.isActive(now) }

    override fun saveIfSharing(memberId: UUID, coordinate: Coordinate, now: Instant): List<UUID> {
        val value = with(coordinate) { "$latitude,$longitude,$accuracy,${now.toEpochMilli()}" }
        val rooms = redis.execute(
            SAVE,
            keys(memberId),
            value,
            now.toEpochMilli().toString(),
            LiveLocation.MAX_AGE.toMillis().toString(),
        )
        return rooms.orEmpty().map { UUID.fromString(it.toString()) }
    }

    override fun findParticipants(roomId: UUID, memberIds: List<UUID>): List<LiveParticipant> {
        if (memberIds.isEmpty()) return emptyList()
        val locations = redis.opsForValue().multiGet(memberIds.map(::locationKey)).orEmpty()
        return memberIds.mapIndexed { i, memberId ->
            val expiresAt = redis.opsForHash<String, String>().get(sharingKey(memberId), roomId.toString())
            LiveParticipant(
                memberId,
                expiresAt?.let { toSharing(roomId, memberId, it) },
                locations.getOrNull(i)?.let(::toLocation),
            )
        }
    }

    private fun toSharing(roomId: UUID, memberId: UUID, expiresAt: String) = Sharing(roomId, memberId, expiresAt.toLong().takeIf { it != UNTIL_OFF }?.let(Instant::ofEpochMilli))

    private fun toLocation(value: String): LiveLocation {
        val (latitude, longitude, accuracy, receivedAt) = value.split(",")
        val at = Instant.ofEpochMilli(receivedAt.toLong())
        return LiveLocation(Coordinate(latitude.toDouble(), longitude.toDouble(), accuracy.toDouble()), at, at + LiveLocation.MAX_AGE)
    }

    private fun keys(memberId: UUID) = listOf(sharingKey(memberId), locationKey(memberId))

    private fun sharingKey(memberId: UUID) = "eodiya:sharing:$memberId"

    private fun locationKey(memberId: UUID) = "eodiya:location:$memberId"

    private companion object {
        const val UNTIL_OFF = 0L

        // 지난 공유를 치우고, 남은 방 목록과 가장 늦게 꺼지는 시각(0 이면 끌 때까지)을 구한다
        const val PRUNE = """
            local function prune(key, now)
              local entries, rooms, latest = redis.call('HGETALL', key), {}, 1
              for i = 1, #entries, 2 do
                local expiresAt = tonumber(entries[i + 1])
                if expiresAt == 0 or expiresAt > now then
                  rooms[#rooms + 1] = entries[i]
                  if expiresAt == 0 or latest == 0 then latest = 0 else latest = math.max(latest, expiresAt) end
                else
                  redis.call('HDEL', key, entries[i])
                end
              end
              return rooms, latest
            end
        """

        val STOP: RedisScript<Long> = RedisScript.of(
            PRUNE + """
            redis.call('HDEL', KEYS[1], ARGV[1])
            local rooms = prune(KEYS[1], tonumber(ARGV[2]))
            if #rooms == 0 then redis.call('DEL', KEYS[2]) end
            return #rooms
            """,
            Long::class.javaObjectType,
        )

        val SAVE: RedisScript<List<*>> = RedisScript.of(
            PRUNE + """
            local now = tonumber(ARGV[2])
            local rooms, latest = prune(KEYS[1], now)
            if #rooms == 0 then
              redis.call('DEL', KEYS[2])
              return rooms
            end
            local ttl = tonumber(ARGV[3])
            if latest ~= 0 then ttl = math.min(ttl, latest - now) end
            redis.call('SET', KEYS[2], ARGV[1], 'PX', ttl)
            return rooms
            """,
            List::class.java,
        )
    }
}
