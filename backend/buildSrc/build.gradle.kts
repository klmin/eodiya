plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
}

// 모든 서비스가 쓰는 플러그인의 버전
dependencies {
    // Spring Boot 가 관리하는 kotlin.version 과 맞춘다
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    implementation("org.jetbrains.kotlin:kotlin-allopen:2.4.21")
    implementation("org.jetbrains.kotlin:kotlin-noarg:2.4.21")
    implementation("org.springframework.boot:spring-boot-gradle-plugin:4.2.1")
    implementation("io.spring.gradle:dependency-management-plugin:1.1.7")
    implementation("com.diffplug.spotless:spotless-plugin-gradle:8.12.0")
}
