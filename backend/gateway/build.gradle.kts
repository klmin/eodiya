plugins {
    id("eodiya.service")
}

dependencies {
    implementation(platform("org.springframework.cloud:spring-cloud-dependencies:2026.0.1"))
    implementation("org.springframework.cloud:spring-cloud-starter-gateway-server-webflux")

    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webflux-test")
}
