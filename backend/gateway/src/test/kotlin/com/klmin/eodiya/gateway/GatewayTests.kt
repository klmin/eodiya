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
            "GET /api/session/echo?q=%EA%B0%80 HTTP/1.1",
            "Host: eodiya.example:3000",
            "X-Forwarded-For: 203.0.113.7",
            "X-Forwarded-Proto: https",
            "X-Forwarded-Port: 3000",
            "Cookie: EODIYA_SESSION=abc",
        )

        assertThat(received).contains(
            "uri=/api/session/echo?q=%EA%B0%80",
            "host=eodiya.example:3000",
            "x-forwarded-for=203.0.113.7\n",
            "x-forwarded-proto=https",
            "x-forwarded-port=3000",
            "cookie=EODIYA_SESSION=abc",
        )
    }

    @Test
    fun turnsTheSessionIntoAnIdentityForOtherServices() {
        val received = raw(
            "PUT /api/push/echo HTTP/1.1",
            "Host: eodiya.example",
            "Content-Length: 0",
            "Cookie: EODIYA_SESSION=abc",
            "X-XSRF-TOKEN: csrf",
            "Authorization: Bearer forged",
        )

        assertThat(received).contains("authorization=Bearer signed-PUT-csrf").doesNotContain("forged", "EODIYA_SESSION")
        assertThat(received.lowercase()).contains("set-cookie: xsrf-token=new")
    }

    @Test
    fun answersHeadRequestsOfOtherServices() {
        assertThat(raw("HEAD /api/push/echo HTTP/1.1", "Host: eodiya.example", "Cookie: EODIYA_SESSION=abc")).startsWith("HTTP/1.1 200")
    }

    @Test
    fun answersForTheServiceWhenThereIsNoLogin() {
        val response = get("/api/push/echo")

        assertThat(response.statusCode()).isEqualTo(401)
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json")
        assertThat(response.body()).isEqualTo("로그인 필요")
    }

    @Test
    fun dropsIdentitiesSentFromOutside() {
        val received = raw("GET /api/session/echo HTTP/1.1", "Host: eodiya.example", "Authorization: Bearer forged")

        assertThat(received).contains("uri=/api/session/echo").doesNotContain("forged")
    }

    // HTTPS 는 앞에서 풀리므로 여기에는 http 로 온다. Origin 확인은 location 이 하니, 막지 않고 그대로 넘겨야 한다
    @Test
    fun leavesTheOriginCheckOfWebSocketsToTheService() {
        raw(
            "GET /api/ws/rooms/1 HTTP/1.1",
            "Host: eodiya.example",
            "Cookie: EODIYA_SESSION=abc",
            "Origin: https://eodiya.example",
            "X-Forwarded-Proto: https",
            "Upgrade: websocket",
            "Sec-WebSocket-Version: 13",
            "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==",
            connection = "Upgrade",
        )

        assertThat(handshakes.poll(5, TimeUnit.SECONDS))
            .contains("origin=https://eodiya.example", "host=eodiya.example", "x-forwarded-proto=https", "authorization=Bearer signed-GET-null")
    }

    @Test
    fun sendsEachPathToItsServiceWithAnIdentity() {
        val paths = mapOf(
            "location" to listOf("/api/rooms/1/live", "/api/rooms/1/sharing", "/api/rooms/1/sharing/destination", "/api/rooms/1/nearby", "/api/rooms/1/places/search", "/api/me/sharings", "/api/me/location"),
            "push" to listOf("/api/push/echo"),
            "room" to listOf("/api/rooms", "/api/rooms/1", "/api/rooms/1/messages", "/api/rooms/1/participants/me", "/api/invitations/code/participants", "/api/me/blocks", "/api/me/blocks/1", "/api/me/read-receipts", "/api/me/messages", "/api/operator/reports", "/api/operator/reports/1/message", "/api/operator/chat-stats"),
        )

        paths.forEach { (service, uris) ->
            uris.forEach { uri ->
                assertThat(raw("GET $uri HTTP/1.1", "Host: eodiya.example", "Cookie: EODIYA_SESSION=abc"))
                    .contains("service=$service", "uri=$uri", "authorization=Bearer signed-GET-null")
                    .doesNotContain("EODIYA_SESSION")
            }
        }
    }

    // 로그인하는 곳만 세션 쿠키를 받는다
    @Test
    fun sendsAccountPathsToMemberWithTheSession() {
        listOf("/api/session", "/api/login/sso/callback", "/api/login/sso/jwks", "/api/login/sso/logout", "/api/me", "/api/me/nickname", "/api/me/withdrawal", "/api/operator/suspended-members", "/api/operator/suspended-members/1").forEach { uri ->
            assertThat(raw("GET $uri HTTP/1.1", "Host: eodiya.example", "Cookie: EODIYA_SESSION=abc"))
                .contains("service=member", "uri=$uri", "cookie=EODIYA_SESSION=abc")
        }
    }

    @Test
    fun leavesActuatorOutOfTheRequestMetrics() {
        assertThat(get("/actuator/health", managementPort).statusCode()).isEqualTo(200)
        get("/api/session/echo")

        val uris = meterRegistry.find("http.server.requests").timers().map { it.id.getTag("uri") }
        assertThat(uris).isNotEmpty().noneMatch { it!!.startsWith("/actuator") }
    }

    @Test
    fun opensOnlyTheApi() {
        assertThat(get("/actuator/health").statusCode()).isEqualTo(404)
        assertThat(get("/v3/api-docs").statusCode()).isEqualTo(404)
        assertThat(get("/internal/identity").statusCode()).isEqualTo(404)
        assertThat(get("/internal/members/1").statusCode()).isEqualTo(404)
        assertThat(get("/internal/rooms/1/presence").statusCode()).isEqualTo(404)
    }

    @Test
    fun answersWithProblemDetailsWhenTheServiceIsDown() {
        val response = get("/api/session/hangup")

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

        private val services = listOf("member", "room", "push", "location").associateWith(::fake)

        private fun fake(service: String) = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/") { exchange -> exchange.answer(200, (exchange.headerLines() + "uri=${exchange.requestURI}" + "service=$service").joinToString("\n")) }
            createContext("/internal/identity") { exchange ->
                if (exchange.requestHeaders.getFirst("Cookie") == "EODIYA_SESSION=abc") {
                    exchange.responseHeaders.add("Set-Cookie", "XSRF-TOKEN=new")
                    exchange.answer(200, "signed-${exchange.requestMethod}-${exchange.requestHeaders.getFirst("X-XSRF-TOKEN")}")
                } else {
                    exchange.responseHeaders.add("Content-Type", "application/problem+json")
                    exchange.answer(401, "로그인 필요")
                }
            }
            createContext("/api/ws/") { exchange ->
                handshakes += exchange.headerLines()
                exchange.sendResponseHeaders(400, -1)
                exchange.close()
            }
            createContext("/api/session/hangup") { it.close() }
            start()
        }

        private fun HttpExchange.answer(status: Int, body: String) {
            val head = requestMethod == "HEAD"
            sendResponseHeaders(status, if (head) -1 else body.toByteArray().size.toLong())
            if (!head) responseBody.use { it.write(body.toByteArray()) }
        }

        private fun HttpExchange.headerLines() = requestHeaders.map { (name, values) -> "${name.lowercase()}=${values.joinToString(",")}" }

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            services.forEach { (name, server) -> registry.add("${name.uppercase()}_URL") { "http://127.0.0.1:${server.address.port}" } }
        }

        @JvmStatic
        @AfterAll
        fun stop() = services.values.forEach { it.stop(0) }
    }
}
