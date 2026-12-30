package com.klmin.eodiya

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.kafka.KafkaContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    fun postgresContainer() = PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"))

    @Bean
    @ServiceConnection
    fun kafkaContainer() = KafkaContainer(DockerImageName.parse("apache/kafka:4.4.0")).withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "true")
}
