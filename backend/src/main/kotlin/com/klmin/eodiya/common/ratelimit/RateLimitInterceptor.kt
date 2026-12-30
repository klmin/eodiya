package com.klmin.eodiya.common.ratelimit

import com.klmin.eodiya.common.error.TooManyRequestsException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerInterceptor
import java.net.Inet6Address
import java.net.InetAddress
import java.time.Duration
import java.util.HexFormat

/** @RateLimited 가 붙은 메서드를 부르기 전에 센다. 본문을 읽기 전이라 잘못된 요청도 센다. */
class RateLimitInterceptor(private val rateLimiter: RateLimiter) : HandlerInterceptor {

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        val rule = (handler as? HandlerMethod)?.getMethodAnnotation(RateLimited::class.java) ?: return true
        val caller = when (rule.by) {
            RateLimited.Caller.MEMBER -> checkNotNull(request.userPrincipal) { "login required: ${rule.name}" }.name
            RateLimited.Caller.ADDRESS -> addressKey(request.remoteAddr)
        }
        rateLimiter.tryUse("${rule.name}:$caller", rule.limit, Duration.ofSeconds(rule.periodSeconds))?.let { throw TooManyRequestsException(it) }
        return true
    }

    // IPv6 는 한 사람이 /64 를 통째로 쓰므로 주소 하나가 아니라 앞 64비트로 센다.
    // 프록시가 넘긴 값이라 주소가 아닐 수도 있다. 그대로 키로 쓰면 값을 바꿔 가며 피할 수 있어서 한데 모아 센다
    private fun addressKey(remoteAddr: String): String = try {
        val address = InetAddress.ofLiteral(remoteAddr.replace(IPV4_PORT, "$1"))
        if (address is Inet6Address) HexFormat.of().formatHex(address.address, 0, 8) else address.hostAddress
    } catch (_: IllegalArgumentException) {
        "unknown"
    }

    private companion object {
        // 포트를 붙여 넘기는 로드 밸런서가 있다
        val IPV4_PORT = Regex("^([0-9.]+):[0-9]+$")
    }
}
