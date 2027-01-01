package com.klmin.eodiya

import com.klmin.eodiya.member.application.port.`in`.AgreeToTermsUseCase
import com.klmin.eodiya.member.application.port.`in`.SignInUseCase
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
    fun kafkaContainer() = KafkaContainer(DockerImageName.parse("apache/kafka:4.4.0"))

    @Bean
    @ServiceConnection(name = "redis")
    fun redisContainer(): GenericContainer<*> = GenericContainer(DockerImageName.parse("redis:8-alpine")).withExposedPorts(6379)

    @Bean
    fun fakeSso() = FakeSso()

    @Bean
    fun ssoAddress(fakeSso: FakeSso) = DynamicPropertyRegistrar { it.add("eodiya.sso.issuer", fakeSso::issuer) }

    @Bean
    fun operatorAccount() = DynamicPropertyRegistrar { it.add("eodiya.operator-accounts") { OPERATOR } }

    @Bean
    fun testMembers(signInUseCase: SignInUseCase, agreeToTermsUseCase: AgreeToTermsUseCase, fakeSso: FakeSso) = TestMembers(signInUseCase, agreeToTermsUseCase, fakeSso)

    companion object {
        /** 운영자로 정해 둔 계정 번호. */
        const val OPERATOR = "operator"
    }
}
