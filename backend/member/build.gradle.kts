plugins {
    id("eodiya.jpa-service")
}

dependencies {
    // 로그인 세션을 Redis 에 둔다. 서버를 다시 띄우거나 늘려도 로그인이 유지된다
    implementation("org.springframework.boot:spring-boot-starter-session-data-redis")
    // 메일 발송 (SES). HTTP 는 JDK 것을 써서 Netty, Apache 클라이언트는 뺀다
    implementation(platform("software.amazon.awssdk:bom:2.61.8"))
    implementation("software.amazon.awssdk:sesv2") {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
        exclude(group = "software.amazon.awssdk", module = "apache-client")
        exclude(group = "software.amazon.awssdk", module = "apache5-client")
    }
    implementation("software.amazon.awssdk:url-connection-client")

    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    testImplementation("com.ninja-squad:springmockk:5.0.1")
}
