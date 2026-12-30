package com.klmin.eodiya.location.adapter.out.redis

import com.klmin.eodiya.common.config.LOGIN_ENDED_CHANNEL
import com.klmin.eodiya.location.application.port.out.EndedLoginPort
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Component
import java.time.Duration

@Component
internal class RedisEndedLoginAdapter(private val redis: StringRedisTemplate) : EndedLoginPort {

    // 먼저 적고 알린다. 연결하는 쪽은 먼저 붙고 확인하므로 어느 순서로 겹쳐도 한쪽은 걸린다
    override fun end(loginIds: List<String>) = loginIds.forEach {
        redis.opsForValue().set(key(it), "", REMEMBER)
        redis.convertAndSend(LOGIN_ENDED_CHANNEL, it)
    }

    override fun isEnded(loginId: String): Boolean = redis.hasKey(key(loginId))

    private fun key(loginId: String) = "eodiya:ended-login:$loginId"

    private companion object {
        val REMEMBER: Duration = Duration.ofMinutes(5)
    }
}
