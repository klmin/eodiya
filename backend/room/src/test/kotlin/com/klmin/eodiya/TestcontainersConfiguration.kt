package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.FollowMembersUseCase
import com.klmin.eodiya.testing.FakeMemberService
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.test.context.DynamicPropertyRegistrar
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
    fun kafkaContainer() = KafkaContainer(DockerImageName.parse("apache/kafka:4.4.0")).withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "true")

    @Bean
    @ServiceConnection(name = "redis")
    fun redisContainer(): GenericContainer<*> = GenericContainer(DockerImageName.parse("redis:8-alpine")).withExposedPorts(6379)

    @Bean(destroyMethod = "stop")
    fun fakeMembers() = FakeMemberService()

    @Bean
    fun memberUrl(fakeMembers: FakeMemberService) = DynamicPropertyRegistrar { it.add("MEMBER_URL") { fakeMembers.url } }

    @Bean
    fun testMembers(followMembersUseCase: FollowMembersUseCase) = TestMembers(followMembersUseCase)
}
