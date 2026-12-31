plugins {
    id("eodiya.jpa-service")
}

dependencies {
    // 로그인 세션을 Redis 에 둔다. 서버를 다시 띄우거나 늘려도 로그인이 유지된다
    implementation("org.springframework.boot:spring-boot-starter-session-data-redis")
    // 로그인 서버(auth-service)의 OIDC 클라이언트 (ADR 0022)
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")

    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
}
