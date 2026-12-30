package com.klmin.eodiya.member.adapter.out.redis

import com.klmin.eodiya.common.error.TooManyRequestsException
import com.klmin.eodiya.common.ratelimit.RateLimiter
import com.klmin.eodiya.member.application.port.out.EmailCodePort
import com.klmin.eodiya.member.domain.EmailCodePurpose
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.RedisScript
import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.HexFormat

/** email-code:{purpose}:{이메일의 SHA-256} 해시. 키는 트레이스에 남으므로 이메일을 그대로 넣지 않는다. code 와 틀린 횟수(misses)를 10분 동안 둔다. */
@Component
internal class RedisEmailCodeAdapter(
    private val redis: StringRedisTemplate,
    private val rateLimiter: RateLimiter,
) : EmailCodePort {

    private val random = SecureRandom()

    override fun issue(email: String, purpose: EmailCodePurpose): String {
        // 남의 메일함을 채우는 것과, 코드를 계속 새로 받아 가며 맞히는 것을 막는다
        rateLimiter.tryUse(rateKey(email, purpose), MAX_ISSUES, Duration.ofHours(1))?.let { throw TooManyRequestsException(it) }
        val code = "%08d".format(random.nextInt(100_000_000))
        redis.execute(ISSUE, listOf(key(email, purpose)), code, VALID_FOR.toMillis().toString())
        return code
    }

    override fun giveBack(email: String, purpose: EmailCodePurpose) = rateLimiter.giveBack(rateKey(email, purpose))

    override fun consume(email: String, purpose: EmailCodePurpose, code: String): Boolean = redis.execute(CONSUME, listOf(key(email, purpose)), code, MAX_MISSES.toString()) == 1L

    private fun key(email: String, purpose: EmailCodePurpose) = "eodiya:email-code:$purpose:${digest(email)}"

    private fun rateKey(email: String, purpose: EmailCodePurpose) = "email-code:$purpose:${digest(email)}"

    private fun digest(email: String) = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(email.toByteArray()))

    private companion object {
        const val MAX_ISSUES = 5
        const val MAX_MISSES = 5
        val VALID_FOR: Duration = Duration.ofMinutes(10)

        val ISSUE: RedisScript<Long> = RedisScript.of(
            """
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], 'code', ARGV[1])
            return redis.call('PEXPIRE', KEYS[1], ARGV[2])
            """.trimIndent(),
            Long::class.javaObjectType,
        )

        // 확인과 지우기를 한 번에 한다. 나누면 같은 코드를 동시에 두 번 쓰거나 정해진 횟수보다 더 맞혀 볼 수 있다
        val CONSUME: RedisScript<Long> = RedisScript.of(
            """
            local code = redis.call('HGET', KEYS[1], 'code')
            if not code then return 0 end
            if code == ARGV[1] then
              redis.call('DEL', KEYS[1])
              return 1
            end
            if redis.call('HINCRBY', KEYS[1], 'misses', 1) >= tonumber(ARGV[2]) then redis.call('DEL', KEYS[1]) end
            return 0
            """.trimIndent(),
            Long::class.javaObjectType,
        )
    }
}
