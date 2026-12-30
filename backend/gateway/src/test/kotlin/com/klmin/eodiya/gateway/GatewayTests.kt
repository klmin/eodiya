package com.klmin.eodiya.gateway

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.micrometer.core.instrument.MeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalManagementPort
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@AutoConfigureMetrics
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = ["management.server.port=0"])
class GatewayTests {

    @LocalServerPort
    private var port: Int = 0

    @LocalManagementPort
    private var managementPort: Int = 0

    @Autowired
    private lateinit var meterRegistry: MeterRegistry

    // 횟수 제한은 접속 주소로 세고, WebSocket 은 Origin 을 요청 주소와 비교한다. 둘 다 원래 값이 그대로 가야 한다
    @Test
    fun keepsWhatTheBrowserSent() {
        val received = raw(
            "GET /api/echo?q=%EA%B0%80 HTTP/1.1",
            "Host: eodiya.example:3000",
            "X-Forwarded-For: 203.0.113.7",
            "X-Forwarded-Proto: https",
            "X-Forwarded-Port: 3000",
            "Cookie: EODIYA_SESSION=abc",
        )

        assertThat(received).contains(
            "uri=/api/echo?q=%EA%B0%80",
            "host=eodiya.example:3000",
            "x-forwarded-for=203.0.113.7\n",
            "x-forwarded-proto=https",
            "x-forwarded-port=3000",
            "cookie=EODIYA_SESSION=abc",
        )
    }

    // HTTPS 는 앞에서 풀리므로 여기에는 http 로 온다. Origin 확인은 core 가 하니, 막지 않고 그대로 넘겨야 한다
    @Test
    fun leavesTheOriginCheckOfWebSocketsToTheService() {
        raw(
            "GET /api/socket HTTP/1.1",
            "Host: eodiya.example",
            "Origin: https://eodiya.example",
            "X-Forwarded-Proto: https",
            "Upgrade: websocket",
            "Sec-WebSocket-Version: 13",
            "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==",
            connection = "Upgrade",
        )

        assertThat(handshakes.poll(5, TimeUnit.SECONDS))
            .contains("origin=https://eodiya.example", "host=eodiya.example", "x-forwarded-proto=https")
    }

    @Test
    fun leavesActuatorOutOfTheRequestMetrics() {
        assertThat(get("/actuator/health", managementPort).statusCode()).isEqualTo(200)
        get("/api/echo")

        val uris = meterRegistry.find("http.server.requests").timers().map { it.id.getTag("uri") }
        assertThat(uris).isNotEmpty().noneMatch { it!!.startsWith("/actuator") }
    }

    @Test
    fun opensOnlyTheApi() {
        assertThat(get("/actuator/health").statusCode()).isEqualTo(404)
        assertThat(get("/v3/api-docs").statusCode()).isEqualTo(404)
    }

    @Test
    fun answersWithProblemDetailsWhenTheServiceIsDown() {
        val response = get("/api/hangup")

        assertThat(response.statusCode()).isEqualTo(503)
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json")
        assertThat(response.body()).contains("잠시 후 다시")
    }

    private fun get(path: String, port: Int = this.port) = HttpClient.newHttpClient()
        .send(HttpRequest.newBuilder(URI("http://localhost:$port$path")).build(), BodyHandlers.ofString())

    // JDK 의 HttpClient 는 Host 를 바꾸지 못한다
    private fun raw(vararg lines: String, connection: String = "close"): String = Socket("127.0.0.1", port).use { socket ->
        socket.soTimeout = 5_000
        socket.getOutputStream().write((lines.toList() + "Connection: $connection" + "" + "").joinToString("\r\n").toByteArray())
        socket.getInputStream().readAllBytes().decodeToString()
    }

    companion object {
        private val handshakes = LinkedBlockingQueue<List<String>>()

        private val service = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/echo") { exchange ->
                val body = (exchange.headerLines() + "uri=${exchange.requestURI}").joinToString("\n").toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            createContext("/api/socket") { exchange ->
                handshakes += exchange.headerLines()
                exchange.sendResponseHeaders(400, -1)
                exchange.close()
            }
            createContext("/api/hangup") { it.close() }
            start()
        }

        private fun HttpExchange.headerLines() = requestHeaders.map { (name, values) -> "${name.lowercase()}=${values.joinToString(",")}" }

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("CORE_URL") { "http://127.0.0.1:${service.address.port}" }
        }

        @JvmStatic
        @AfterAll
        fun stop() = service.stop(0)
    }
}
