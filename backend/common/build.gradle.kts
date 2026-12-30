// API 서비스들이 같이 쓰는 기술 코드. 업무 규칙과 데이터는 두지 않는다
plugins {
    id("eodiya.kotlin")
    `java-library`
    `java-test-fixtures`
}

dependencies {
    api("org.springframework.boot:spring-boot-starter-webmvc")
    api("org.springframework.boot:spring-boot-starter-validation")
    api("org.springframework.boot:spring-boot-starter-kafka")
    api("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    api("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.1")
    api("tools.jackson.module:jackson-module-kotlin")
    api("com.github.f4b6a3:uuid-creator:6.1.1") // UUIDv7
    // 횟수 제한은 Redis 를 쓰는 서비스에서만 켜진다
    compileOnly("org.springframework.boot:spring-boot-starter-data-redis")
    // outbox 는 DB 가 있고 이벤트를 내보내는 서비스에서만 켜진다
    compileOnly("org.springframework.boot:spring-boot-starter-jdbc")
    // 현재 트레이스 id 를 메트릭 exemplar 에 넣을 때 쓴다. 에이전트가 붙으면 에이전트의 트레이스로 연결되고, 없으면 아무 동작도 하지 않는다
    implementation("io.opentelemetry:opentelemetry-api")
    implementation("io.micrometer:micrometer-registry-prometheus")
    testImplementation("io.opentelemetry:opentelemetry-sdk-testing")

    testFixturesApi("com.tngtech.archunit:archunit-junit5:1.5.1")
    testFixturesCompileOnly("org.springframework.boot:spring-boot-starter-jdbc")
    testFixturesImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    testFixturesImplementation("org.springframework.boot:spring-boot-starter-test")
    testFixturesImplementation("org.jetbrains.kotlin:kotlin-reflect")
    testFixturesImplementation("tools.jackson.module:jackson-module-kotlin")
}
