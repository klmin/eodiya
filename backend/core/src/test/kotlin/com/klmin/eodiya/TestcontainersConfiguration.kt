package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.SignUpUseCase
import com.klmin.eodiya.member.application.port.out.EmailCodePort
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.testcontainers.containers.GenericContainer
import org.testcontainers.kafka.KafkaContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    fun postgresContainer() = PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"))
        .apply { setCommand("postgres", "-c", "fsync=off", "-c", "wal_level=logical") }

    @Bean
    @ServiceConnection
    fun kafkaContainer() = KafkaContainer(DockerImageName.parse("apache/kafka:4.3.0"))

    @Bean
    @ServiceConnection(name = "redis")
    fun redisContainer(): GenericContainer<*> = GenericContainer(DockerImageName.parse("redis:8-alpine")).withExposedPorts(6379)

    @Bean
    @Primary
    fun testMailbox() = TestMailbox()

    @Bean
    fun testMembers(signUpUseCase: SignUpUseCase, emailCodePort: EmailCodePort) = TestMembers(signUpUseCase, emailCodePort)
}
