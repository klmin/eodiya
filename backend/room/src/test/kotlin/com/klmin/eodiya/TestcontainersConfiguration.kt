package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.FollowMembersUseCase
import com.klmin.eodiya.testing.FakeMemberService
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.test.context.DynamicPropertyRegistrar
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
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

    @Bean
    fun s3Container(): GenericContainer<*> = GenericContainer(DockerImageName.parse("adobe/s3mock:5.2.3"))
        .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", "photos")
        .withExposedPorts(9090)
        .waitingFor(Wait.forHttp("/").forPort(9090))

    @Bean
    fun photoEndpoint(s3Container: GenericContainer<*>) = DynamicPropertyRegistrar { it.add("PHOTO_ENDPOINT") { "http://${s3Container.host}:${s3Container.getMappedPort(9090)}" } }

    @Bean
    fun mailpitContainer(): GenericContainer<*> = GenericContainer(DockerImageName.parse("axllent/mailpit:v1.35")).withExposedPorts(8025).waitingFor(Wait.forHttp("/readyz").forPort(8025))

    @Bean
    fun mailpitUrl(mailpitContainer: GenericContainer<*>) = DynamicPropertyRegistrar { it.add("MAILPIT_URL") { "http://${mailpitContainer.host}:${mailpitContainer.getMappedPort(8025)}" } }

    @Bean(destroyMethod = "stop")
    fun fakeMembers() = FakeMemberService()

    @Bean
    fun memberUrl(fakeMembers: FakeMemberService) = DynamicPropertyRegistrar { it.add("MEMBER_URL") { fakeMembers.url } }

    @Bean
    fun testMembers(followMembersUseCase: FollowMembersUseCase) = TestMembers(followMembersUseCase)
}
