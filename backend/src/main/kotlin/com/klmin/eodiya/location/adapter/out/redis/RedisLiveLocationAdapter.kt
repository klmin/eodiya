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

    override fun startSharing(sharing: Sharing, now: Instant) {
        val expiresAt = sharing.expiresAt?.toEpochMilli() ?: UNTIL_OFF
        redis.execute(START, keys(sharing.memberId), sharing.roomId.toString(), expiresAt.toString(), now.toEpochMilli().toString())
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
        val values = redis.execute(READ, memberIds.flatMap(::keys), roomId.toString()).orEmpty()
        return memberIds.zip(values.chunked(2)) { memberId, (expiresAt, location) ->
            LiveParticipant(
                memberId,
                expiresAt.toString().ifEmpty { null }?.let { toSharing(roomId, memberId, it) },
                location.toString().ifEmpty { null }?.let(::toLocation),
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

        // settle: 지난 공유를 치우고, 남은 공유가 모두 끝나는 때보다 위치가 오래 남지 않게 맞춘다. 남은 방 목록을 돌려준다.
        // 공유나 위치를 바꾸는 스크립트는 모두 마지막에 이것을 부른다
        const val SETTLE = """
            local function settle(now)
              local entries, rooms, latest, untilOff = redis.call('HGETALL', KEYS[1]), {}, 0, false
              for i = 1, #entries, 2 do
                local expiresAt = tonumber(entries[i + 1])
                if expiresAt == 0 or expiresAt > now then
                  rooms[#rooms + 1] = entries[i]
                  untilOff = untilOff or expiresAt == 0
                  latest = math.max(latest, expiresAt)
                else
                  redis.call('HDEL', KEYS[1], entries[i])
                end
              end
              if #rooms == 0 then
                redis.call('DEL', KEYS[2])
              elseif not untilOff and redis.call('PTTL', KEYS[2]) > latest - now then
                redis.call('PEXPIRE', KEYS[2], latest - now)
              end
              return rooms
            end
        """

        val START = script(
            """
            redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
            return settle(tonumber(ARGV[3]))
            """,
        )

        val STOP = script(
            """
            redis.call('HDEL', KEYS[1], ARGV[1])
            return settle(tonumber(ARGV[2]))
            """,
        )

        val SAVE = script(
            """
            redis.call('SET', KEYS[2], ARGV[1], 'PX', ARGV[3])
            return settle(tonumber(ARGV[2]))
            """,
        )

        // 회원마다 [꺼지는 시각, 위치]. 없으면 빈 문자열
        val READ = script(
            """
            local values = {}
            for i = 1, #KEYS, 2 do
              values[i] = redis.call('HGET', KEYS[i], ARGV[1]) or ''
              values[i + 1] = redis.call('GET', KEYS[i + 1]) or ''
            end
            return values
            """,
        )

        fun script(body: String): RedisScript<List<*>> = RedisScript.of(SETTLE + body, List::class.java)
    }
}
