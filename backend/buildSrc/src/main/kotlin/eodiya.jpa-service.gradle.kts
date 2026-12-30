// PostgreSQL 에 JPA 로 저장하는 API 서비스. 데이터베이스 이름은 서비스 이름과 같다
plugins {
    id("eodiya.api-service")
    // @Entity 등에 기본 생성자를 만들어 준다 (JPA 가 리플렉션으로 생성할 때 필요)
    kotlin("plugin.jpa")
}

// JPA 엔티티는 지연 로딩 프록시를 만들 수 있게 open 으로 (plugin.spring 은 @Entity 를 열지 않는다)
allOpen {
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.MappedSuperclass")
    annotation("jakarta.persistence.Embeddable")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-kafka")
    testImplementation("org.testcontainers:testcontainers-postgresql")
}
