plugins {
    id("eodiya.api-service")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-websocket")

    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-kafka")
}

// 로컬에서는 compose.yaml 의 Redis 를 쓴다
tasks.bootRun {
    environment("SPRING_DATA_REDIS_PORT", "16379")
}
