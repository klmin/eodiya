plugins {
    id("eodiya.api-service")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-kafka")
    testImplementation("org.testcontainers:testcontainers-postgresql")
}

// 로컬에서는 compose.yaml 의 PostgreSQL 을 쓴다
tasks.bootRun {
    environment("SPRING_DATASOURCE_URL", System.getenv("PUSH_DATASOURCE_URL") ?: "jdbc:postgresql://localhost:15432/push")
    environment("SPRING_DATASOURCE_USERNAME", "eodiya")
    environment("SPRING_DATASOURCE_PASSWORD", "eodiya")
}
