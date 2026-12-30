package com.klmin.eodiya.location.adapter.out.redis

import com.klmin.eodiya.location.application.port.out.LiveLocationPort
import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.Destination
import com.klmin.eodiya.location.domain.LiveLocation
import com.klmin.eodiya.location.domain.LiveParticipant
import com.klmin.eodiya.location.domain.Participant
import com.klmin.eodiya.location.domain.Sharing
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

/**
 * - sharing:{memberId}  해시. 공유를 켠 방 id -> "꺼지는 시각(밀리초, 0 이면 끌 때까지) 그 방에 들어온 시각"
 * - destination:{memberId} 해시. 방 id -> 도착하면 알릴 곳. 방마다 만료 시간이 있어 그 방의 공유가 끝나면 없어진다
 * - location:{memberId} 마지막 위치 하나. 만료 시간이 있고, 켠 방이 없어지면 바로 지운다
 */
@Component
internal class RedisLiveLocationAdapter(private val redis: StringRedisTemplate) : LiveLocationPort {

    override fun startSharing(sharing: Sharing, now: Instant) {
        val value = "${sharing.expiresAt?.toEpochMilli() ?: UNTIL_OFF} ${sharing.joinedAt}"
        redis.execute(START, keys(sharing.memberId), sharing.roomId.toString(), value, now.toEpochMilli().toString())
    }

    override fun stopSharing(roomId: UUID, memberId: UUID, now: Instant) {
        redis.execute(STOP, keys(memberId), roomId.toString(), now.toEpochMilli().toString())
    }

    override fun endParticipation(roomId: UUID, participant: Participant, now: Instant) {
        redis.execute(END, keys(participant.memberId), roomId.toString(), now.toEpochMilli().toString(), participant.joinedAt.toString())
    }

    override fun saveDestination(roomId: UUID, memberId: UUID, destination: Destination, now: Instant): Boolean = redis.execute(
        SAVE_DESTINATION,
        keys(memberId),
        roomId.toString(),
        destination.toText(),
        now.toEpochMilli().toString(),
        Destination.MAX_AGE.toMillis().toString(),
    ).orEmpty().any { it == roomId.toString() }

    override fun deleteDestination(roomId: UUID, memberId: UUID) {
        redis.opsForHash<String, String>().delete(destinationKey(memberId), roomId.toString())
    }

    override fun stopSharingAt(destination: Destination, roomId: UUID, memberId: UUID, now: Instant): Boolean = redis.execute(STOP_AT, keys(memberId), roomId.toString(), destination.toText(), now.toEpochMilli().toString()).orEmpty().isNotEmpty()

    override fun findActiveSharings(memberId: UUID, now: Instant): List<Sharing> {
        val destinations = redis.opsForHash<String, String>().entries(destinationKey(memberId))
        return redis.opsForHash<String, String>().entries(sharingKey(memberId))
            .map { (roomId, sharing) -> toSharing(UUID.fromString(roomId), memberId, sharing).copy(destination = destinations[roomId]?.let(::toDestination)) }
            .filter { it.isActive(now) }
    }

    override fun saveIfSharing(memberId: UUID, coordinate: Coordinate, now: Instant): Map<UUID, Destination?> {
        val value = with(coordinate) { "$latitude,$longitude,$accuracy,${now.toEpochMilli()}" }
        val rooms = redis.execute(
            SAVE,
            keys(memberId),
            value,
            now.toEpochMilli().toString(),
            LiveLocation.MAX_AGE.toMillis().toString(),
        )
        return rooms.orEmpty().map(Any?::toString).chunked(2).associate { (roomId, destination) -> UUID.fromString(roomId) to destination.ifEmpty { null }?.let(::toDestination) }
    }

    override fun findParticipants(roomId: UUID, participants: List<Participant>): List<LiveParticipant> {
        if (participants.isEmpty()) return emptyList()
        val values = redis.execute(READ, participants.flatMap { keys(it.memberId) }, roomId.toString()).orEmpty()
        return participants.zip(values.chunked(2)) { participant, (sharing, location) ->
            LiveParticipant(
                participant,
                sharing.toString().ifEmpty { null }?.let { toSharing(roomId, participant.memberId, it) },
                location.toString().ifEmpty { null }?.let(::toLocation),
            )
        }
    }

    private fun toSharing(roomId: UUID, memberId: UUID, value: String): Sharing {
        val (expiresAt, joinedAt) = value.split(" ")
        return Sharing(roomId, memberId, Instant.parse(joinedAt), expiresAt.toLong().takeIf { it != UNTIL_OFF }?.let(Instant::ofEpochMilli))
    }

    private fun toLocation(value: String): LiveLocation {
        val (latitude, longitude, accuracy, receivedAt) = value.split(",")
        val at = Instant.ofEpochMilli(receivedAt.toLong())
        return LiveLocation(Coordinate(latitude.toDouble(), longitude.toDouble(), accuracy.toDouble()), at, at + LiveLocation.MAX_AGE)
    }

    private fun Destination.toText() = "$latitude,$longitude,$deviceId"

    private fun toDestination(value: String) = value.split(",").let { (latitude, longitude, deviceId) -> Destination(latitude.toDouble(), longitude.toDouble(), deviceId) }

    private fun keys(memberId: UUID) = listOf(sharingKey(memberId), locationKey(memberId), destinationKey(memberId))

    private fun destinationKey(memberId: UUID) = "eodiya:destination:$memberId"

    private fun sharingKey(memberId: UUID) = "eodiya:sharing:$memberId"

    private fun locationKey(memberId: UUID) = "eodiya:location:$memberId"

    private companion object {
        const val UNTIL_OFF = 0L

        // settle: 지난 공유를 치우고, 남은 공유가 모두 끝나는 때보다 위치가 오래 남지 않게 맞춘다. 남은 방 목록을 돌려준다.
        // 공유나 위치를 바꾸는 스크립트는 모두 마지막에 이것을 부른다
        const val SETTLE = """
            local function expiryOf(sharing)
              return tonumber(string.match(sharing, '^%d+'))
            end
            local function settle(now)
              local entries, rooms, latest, untilOff = redis.call('HGETALL', KEYS[1]), {}, 0, false
              for i = 1, #entries, 2 do
                local expiresAt = expiryOf(entries[i + 1])
                if expiresAt == 0 or expiresAt > now then
                  rooms[#rooms + 1] = entries[i]
                  untilOff = untilOff or expiresAt == 0
                  latest = math.max(latest, expiresAt)
                else
                  redis.call('HDEL', KEYS[1], entries[i])
                  redis.call('HDEL', KEYS[3], entries[i])
                end
              end
              if #rooms == 0 then
                redis.call('DEL', KEYS[2], KEYS[3])
              elseif not untilOff and redis.call('PTTL', KEYS[2]) > latest - now then
                redis.call('PEXPIRE', KEYS[2], latest - now)
              end
              return rooms
            end
        """

        val START = script(
            """
            redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
            redis.call('HDEL', KEYS[3], ARGV[1])
            return settle(tonumber(ARGV[3]))
            """,
        )

        val STOP = script(
            """
            redis.call('HDEL', KEYS[1], ARGV[1])
            redis.call('HDEL', KEYS[3], ARGV[1])
            return settle(tonumber(ARGV[2]))
            """,
        )

        // 들어온 시각이 같을 때만 끈다
        val END = script(
            """
            local sharing = redis.call('HGET', KEYS[1], ARGV[1])
            if sharing and string.match(sharing, ' (.+)$') == ARGV[3] then
              redis.call('HDEL', KEYS[1], ARGV[1])
              redis.call('HDEL', KEYS[3], ARGV[1])
            end
            return settle(tonumber(ARGV[2]))
            """,
        )

        // 공유가 켜져 있지 않으면 남기지 않는다
        val SAVE_DESTINATION = script(
            """
            local now = tonumber(ARGV[3])
            local rooms = settle(now)
            local sharing = redis.call('HGET', KEYS[1], ARGV[1])
            if not sharing then return {} end
            local expiresAt = expiryOf(sharing)
            local ttl = tonumber(ARGV[4])
            if expiresAt > 0 then ttl = math.min(ttl, expiresAt - now) end
            redis.call('HSET', KEYS[3], ARGV[1], ARGV[2])
            redis.call('HPEXPIRE', KEYS[3], ttl, 'FIELDS', 1, ARGV[1])
            return rooms
            """,
        )

        // 끈 방의 id 를 돌려준다. 목적지가 그사이 바뀌었거나 없어졌으면 빈 목록
        val STOP_AT = script(
            """
            if redis.call('HGET', KEYS[3], ARGV[1]) ~= ARGV[2] then return {} end
            redis.call('HDEL', KEYS[1], ARGV[1])
            redis.call('HDEL', KEYS[3], ARGV[1])
            settle(tonumber(ARGV[3]))
            return {ARGV[1]}
            """,
        )

        // 켠 방마다 [방 id, 목적지]. 목적지가 없으면 빈 문자열
        val SAVE = script(
            """
            redis.call('SET', KEYS[2], ARGV[1], 'PX', ARGV[3])
            local result = {}
            for _, room in ipairs(settle(tonumber(ARGV[2]))) do
              result[#result + 1] = room
              result[#result + 1] = redis.call('HGET', KEYS[3], room) or ''
            end
            return result
            """,
        )

        // 회원마다 [공유, 위치]. 없으면 빈 문자열
        val READ = script(
            """
            local values = {}
            for i = 1, #KEYS, 3 do
              values[#values + 1] = redis.call('HGET', KEYS[i], ARGV[1]) or ''
              values[#values + 1] = redis.call('GET', KEYS[i + 1]) or ''
            end
            return values
            """,
        )

        fun script(body: String): RedisScript<List<*>> = RedisScript.of(SETTLE + body, List::class.java)
    }
}
