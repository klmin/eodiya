// 서비스 하나(실행되는 Spring Boot 앱)의 공통 빌드 규칙. 서비스는 이것을 적용하고 자기 의존성만 적는다.
// 플러그인 버전은 buildSrc/build.gradle.kts 에 있다
plugins {
    kotlin("jvm")
    // @Component, @Service, @Transactional, @Configuration 등이 붙은 클래스를 open 으로 만든다 (코틀린 클래스는 기본 final -> 프록시 불가)
    kotlin("plugin.spring")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
    // 코드 포맷/린트 (ktlint). ./gradlew build 의 check 에 spotlessCheck 가 포함된다. 고치기: ./gradlew spotlessApply
    id("com.diffplug.spotless")
}

group = "com.klmin"
version = "0.0.1-SNAPSHOT"

kotlin {
    jvmToolchain(25)
    compilerOptions {
        // Spring 7 은 JSpecify(@Nullable)를 쓰고 코틀린 2.x 는 이를 기본으로 엄격하게 반영한다.
        // -Xjsr305=strict 는 아직 JSR-305(javax.annotation) 를 쓰는 라이브러리까지 같은 방식으로 맞춘다.
        // (코틀린 2.4 부터 생성자 프로퍼티의 어노테이션은 기본으로 파라미터와 필드 모두에 붙는다. docs/kotlin-vs-java.md 3번)
        freeCompilerArgs.addAll("-Xjsr305=strict")
        // 경고를 오류로. 지금 경고가 0개라 비용이 없고, null 관련 경고가 쌓이지 않게 막는다
        allWarningsAsErrors = true
        // 파라미터 이름을 바이트코드에 남긴다. 검증 오류의 field("size")와 @RequestParam 이름 추론에 필요
        javaParameters = true
    }
}

repositories {
    mavenCentral()
}

// OpenTelemetry Java 에이전트. 앱 jar에는 넣지 않고 -javaagent 로 붙인다 (bootRun, Docker 이미지)
val otelAgent: Configuration by configurations.creating {
    isTransitive = false
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    // 코틀린 data class 를 JSON 으로 바꾸고 읽는다 (Jackson 3). 기본값, nullable 을 코틀린 방식대로 처리
    implementation("tools.jackson.module:jackson-module-kotlin")
    otelAgent("io.opentelemetry.javaagent:opentelemetry-javaagent:2.34.0")
    implementation("io.micrometer:micrometer-registry-prometheus")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
    // 코틀린용 목 라이브러리. @MockitoBean 대신 @MockkBean
    testImplementation("io.mockk:mockk:1.14.13")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
    useJUnitPlatform()
    testLogging {
        // Docker가 없어 skip된 테스트를 CI 로그에서 바로 보이게
        events("skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    addTestListener(
        object : TestListener {
            override fun beforeSuite(suite: TestDescriptor) {}

            override fun beforeTest(testDescriptor: TestDescriptor) {}

            override fun afterTest(
                testDescriptor: TestDescriptor,
                result: TestResult,
            ) {}

            override fun afterSuite(
                suite: TestDescriptor,
                result: TestResult,
            ) {
                if (suite.parent == null) {
                    println(
                        "Tests: ${result.testCount}, passed: ${result.successfulTestCount}, " +
                            "failed: ${result.failedTestCount}, skipped: ${result.skippedTestCount}",
                    )
                }
            }
        },
    )
}

// Docker 이미지에는 실행 jar(bootJar) 하나만 쓴다
tasks.jar {
    enabled = false
}

// 에이전트 jar를 build/otel 에 고정된 이름으로 둔다. Dockerfile과 bootRun이 이 경로를 쓴다
val otelAgentDir = layout.buildDirectory.dir("otel")
val copyOtelAgent =
    tasks.register<Copy>("copyOtelAgent") {
        from(otelAgent)
        into(otelAgentDir)
        rename { "opentelemetry-javaagent.jar" }
    }

tasks.bootJar {
    dependsOn(copyOtelAgent)
}

// 로컬 실행도 운영과 같이 에이전트를 붙인다. 기본값은 otel-agent.properties, 환경변수(OTEL_*)가 우선한다
tasks.withType<org.springframework.boot.gradle.tasks.run.BootRun> {
    dependsOn(copyOtelAgent)
    // .env, compose.yaml, logs/ 는 서비스들이 같이 쓰므로 backend/ 에서 실행한다
    workingDir = rootDir
    environment("OTEL_SERVICE_NAME", project.name)
    // backend/.env 는 Spring만 읽고 에이전트는 읽지 않는다. 거기 적은 OTEL_* 값은 환경변수로 넘긴다 (OS 환경변수가 우선)
    val dotenv = rootProject.file(".env")
    if (dotenv.isFile) {
        dotenv
            .readLines()
            .map { it.trim() }
            .filter { it.startsWith("OTEL_") && "=" in it }
            .map { it.substringBefore("=").trim() to it.substringAfter("=").trim() }
            .filter { (key, _) -> System.getenv(key) == null }
            .forEach { (key, value) -> environment(key, value) }
    }
    val agentJar = otelAgentDir.map { it.file("opentelemetry-javaagent.jar").asFile.absolutePath }
    val agentConfig = rootProject.file("otel-agent.properties").absolutePath
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            listOf("-javaagent:${agentJar.get()}", "-Dotel.javaagent.configuration-file=$agentConfig")
        },
    )
}

// ktlint 규칙은 루트 .editorconfig 의 [*.{kt,kts}] 를 따른다. jOOQ 생성 코드(build/)는 대상이 아니다
spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint("1.8.0").setEditorConfigPath(rootProject.file("../.editorconfig"))
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint("1.8.0").setEditorConfigPath(rootProject.file("../.editorconfig"))
    }
}
