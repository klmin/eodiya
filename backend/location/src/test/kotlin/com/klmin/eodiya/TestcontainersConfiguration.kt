package com.klmin.eodiya

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.test.context.DynamicPropertyRegistrar
import org.testcontainers.containers.GenericContainer
import org.testcontainers.kafka.KafkaContainer
import org.testcontainers.utility.DockerImageName

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    fun kafkaContainer() = KafkaContainer(DockerImageName.parse("apache/kafka:4.4.0")).withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "true")

    @Bean
    @ServiceConnection(name = "redis")
    fun redisContainer(): GenericContainer<*> = GenericContainer(DockerImageName.parse("redis:8-alpine")).withExposedPorts(6379)

    @Bean(destroyMethod = "stop")
    fun fakeCore() = FakeCore()

    @Bean
    fun coreUrl(fakeCore: FakeCore) = DynamicPropertyRegistrar { it.add("eodiya.core-url") { fakeCore.url } }
}
