package com.klmin.eodiya.gateway

import com.sun.net.httpserver.HttpServer
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = ["management.server.port=0"])
class GatewayTests {

    @LocalServerPort
    private var port: Int = 0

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

    private fun get(path: String) = HttpClient.newHttpClient()
        .send(HttpRequest.newBuilder(URI("http://localhost:$port$path")).build(), BodyHandlers.ofString())

    // JDK 의 HttpClient 는 Host 를 바꾸지 못한다
    private fun raw(vararg lines: String): String = Socket("127.0.0.1", port).use { socket ->
        socket.getOutputStream().write((lines.toList() + "Connection: close" + "" + "").joinToString("\r\n").toByteArray())
        socket.getInputStream().readAllBytes().decodeToString()
    }

    companion object {
        private val service = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/echo") { exchange ->
                val headers = exchange.requestHeaders.map { (name, values) -> "${name.lowercase()}=${values.joinToString(",")}" }
                val body = (headers + "uri=${exchange.requestURI}").joinToString("\n").toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            createContext("/api/hangup") { it.close() }
            start()
        }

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
