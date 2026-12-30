package com.klmin.eodiya

import com.klmin.eodiya.testing.OpenApiSpec
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.testcontainers.junit.jupiter.Testcontainers

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
class OpenApiSpecTests {

    @LocalServerPort
    private var port: Int = 0

    @Test
    fun committedSpecMatchesApi() = OpenApiSpec.verify(port)
}
