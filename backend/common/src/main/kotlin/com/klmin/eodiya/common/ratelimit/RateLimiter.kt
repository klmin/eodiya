package com.klmin.eodiya.common.ratelimit

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Component
import java.time.Duration

/** 서버가 여러 대여도 같이 세도록 Redis 에 센다. 첫 요청부터 period 가 지나면 다시 0 부터 센다. */
@Component
@ConditionalOnClass(StringRedisTemplate::class)
class RateLimiter(private val redis: StringRedisTemplate) {

    /** 한 번 쓴다. 한도를 넘었으면 다시 부를 수 있을 때까지 남은 시간을, 아니면 null 을 준다. */
    fun tryUse(key: String, limit: Int, period: Duration): Duration? = redis
        .execute(USE, listOf("eodiya:rate:$key"), limit.toString(), period.toMillis().toString())
        ?.takeIf { it > 0 }
        ?.let(Duration::ofMillis)

    /** 쓴 것을 하나 되돌린다. */
    fun giveBack(key: String) {
        redis.execute(GIVE_BACK, listOf("eodiya:rate:$key"))
    }

    private companion object {
        // 세는 것과 만료를 한 번에 한다. 나누면 중간에 끊겼을 때 만료 없는 키가 남아 영영 막힌다
        val USE: RedisScript<Long> = RedisScript.of(
            """
            local used = redis.call('INCR', KEYS[1])
            if used == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[2]) end
            if used <= tonumber(ARGV[1]) then return 0 end
            return math.max(redis.call('PTTL', KEYS[1]), 1)
            """.trimIndent(),
            Long::class.javaObjectType,
        )

        // 그사이 만료됐으면 건드리지 않는다. 만료 없는 키가 새로 생기지 않게
        val GIVE_BACK: RedisScript<Long> = RedisScript.of(
            "if tonumber(redis.call('GET', KEYS[1]) or '0') > 0 then return redis.call('DECR', KEYS[1]) end return 0",
            Long::class.javaObjectType,
        )
    }
}
