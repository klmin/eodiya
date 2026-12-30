package com.klmin.eodiya

import com.klmin.eodiya.common.ratelimit.RateLimiter
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.testcontainers.junit.jupiter.Testcontainers
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class RateLimitTests {

    @LocalServerPort
    private var port = 0

    @Autowired
    private lateinit var rateLimiter: RateLimiter

    private val http = HttpClient.newHttpClient()

    @Test
    fun blocksLoginPerAddressAndTellsWhenToRetry() {
        repeat(30) { assertThat(login("203.0.113.7").statusCode()).isEqualTo(401) }

        val blocked = login("203.0.113.7")
        assertThat(blocked.statusCode()).isEqualTo(429)
        assertThat(blocked.headers().firstValueAsLong("Retry-After").asLong).isBetween(1, 600)
        assertThat(blocked.headers().firstValue("Content-Type").get()).startsWith("application/problem+json")
        assertThat(blocked.body()).contains("요청이 너무 많습니다")
        // 앞에 다른 주소를 지어내도 프록시가 마지막에 적은 주소로 센다
        assertThat(login("198.51.100.1, 203.0.113.7").statusCode()).isEqualTo(429)
        assertThat(login("203.0.113.8").statusCode()).isEqualTo(401)
    }

    @Test
    fun countsIpv6ByNetwork() {
        repeat(30) { login("2001:db8:1:1::${it + 1}") }

        assertThat(login("2001:db8:1:1::ffff").statusCode()).isEqualTo(429)
        assertThat(login("2001:db8:1:2::1").statusCode()).isEqualTo(401)
    }

    @Test
    fun toleratesAddressesWithPortAndGarbage() {
        repeat(30) { assertThat(login("203.0.113.20:${5000 + it}").statusCode()).isEqualTo(401) }
        assertThat(login("203.0.113.20:9999").statusCode()).isEqualTo(429)

        repeat(30) { assertThat(login("garbage$it").statusCode()).isEqualTo(401) }
        assertThat(login("garbage").statusCode()).isEqualTo(429)
    }

    @Test
    fun allowsExactlyTheLimitUnderConcurrencyThenResets() {
        val key = "test:${UUID.randomUUID()}"
        val period = Duration.ofSeconds(2)
        Executors.newFixedThreadPool(8).use { pool ->
            val allowed = pool.invokeAll(List(40) { Callable { rateLimiter.tryUse(key, 10, period) } }).count { it.get() == null }
            assertThat(allowed).isEqualTo(10)
        }

        Thread.sleep(period.toMillis() + 100)
        assertThat(rateLimiter.tryUse(key, 10, period)).isNull()
    }

    private fun login(forwardedFor: String): HttpResponse<String> = http.send(
        HttpRequest.newBuilder(URI("http://localhost:$port/api/session"))
            .header("X-Forwarded-For", forwardedFor)
            .header("Cookie", "XSRF-TOKEN=t")
            .header("X-XSRF-TOKEN", "t")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("""{"email":"nobody@example.com","password":"wrong-password"}"""))
            .build(),
        HttpResponse.BodyHandlers.ofString(),
    )
}
