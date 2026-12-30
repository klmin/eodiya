plugins {
    id("eodiya.service")
    // @Entity 등에 기본 생성자를 만들어 준다 (JPA 가 리플렉션으로 생성할 때 필요)
    kotlin("plugin.jpa")
}

// JPA 엔티티는 지연 로딩 프록시를 만들 수 있게 open 으로 (plugin.spring 은 @Entity 를 열지 않는다)
allOpen {
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.MappedSuperclass")
    annotation("jakarta.persistence.Embeddable")
}

// jOOQ 코드 생성 전용 소스셋 (src/jooqCodegen). 앱에는 포함되지 않는다.
val jooqCodegen = sourceSets.create("jooqCodegen")

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-jooq")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-security")
    // 로그인 세션을 Redis 에 둔다. 서버를 다시 띄우거나 늘려도 로그인이 유지된다
    implementation("org.springframework.boot:spring-boot-starter-session-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("com.github.f4b6a3:uuid-creator:6.1.1") // UUIDv7
    // 메일 발송 (SES). HTTP 는 JDK 것을 써서 Netty, Apache 클라이언트는 뺀다
    implementation(platform("software.amazon.awssdk:bom:2.61.8"))
    implementation("software.amazon.awssdk:sesv2") {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
        exclude(group = "software.amazon.awssdk", module = "apache-client")
        exclude(group = "software.amazon.awssdk", module = "apache5-client")
    }
    implementation("software.amazon.awssdk:url-connection-client")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.1")
    // 현재 트레이스 id 를 메트릭 exemplar 에 넣을 때 쓴다. 에이전트가 붙으면 에이전트의 트레이스로 연결되고, 없으면 아무 동작도 하지 않는다
    implementation("io.opentelemetry:opentelemetry-api")
    developmentOnly("org.springframework.boot:spring-boot-docker-compose")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
    testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
    testImplementation("org.springframework.boot:spring-boot-starter-jooq-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-kafka")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("com.ninja-squad:springmockk:5.0.1")
    testImplementation("io.opentelemetry:opentelemetry-sdk-testing")

    "jooqCodegenImplementation"("org.jooq:jooq-codegen")
    "jooqCodegenImplementation"("org.flywaydb:flyway-core")
    "jooqCodegenImplementation"("org.flywaydb:flyway-database-postgresql")
    "jooqCodegenImplementation"("org.testcontainers:testcontainers-postgresql")
    "jooqCodegenRuntimeOnly"("org.postgresql:postgresql")
    "jooqCodegenRuntimeOnly"("org.slf4j:slf4j-simple")
}

// Flyway 마이그레이션 -> 임시 PostgreSQL(Testcontainers) -> jOOQ 코드 생성
// 마이그레이션 파일이 바뀔 때만 다시 실행된다.
val migrationDir = layout.projectDirectory.dir("src/main/resources/db/migration")
val jooqOutputDir = layout.buildDirectory.dir("generated-sources/jooq")
val jooqPackage = "com.klmin.eodiya.common.jooq"

val generateJooq =
    tasks.register<JavaExec>("generateJooq") {
        group = "build"
        description = "Flyway 마이그레이션으로 jOOQ 코드를 생성한다 (Docker 필요)"
        classpath = jooqCodegen.runtimeClasspath
        // 코틀린 최상위 main 함수는 <파일이름>Kt 클래스로 컴파일된다
        mainClass = "codegen.JooqCodegenKt"
        // 안내 메시지(한글)가 Windows 기본 인코딩(MS949)으로 나와 Gradle 출력에서 깨지지 않게
        jvmArgs("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
        inputs.dir(migrationDir).withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.files(jooqCodegen.runtimeClasspath).withNormalizer(ClasspathNormalizer::class)
        // 패키지를 바꾸면 다시 생성되게 입력으로 등록한다
        inputs.property("jooqPackage", jooqPackage)
        outputs.dir(jooqOutputDir)
        outputs.cacheIf { true }
        argumentProviders.add(
            CommandLineArgumentProvider {
                listOf(
                    migrationDir.asFile.absolutePath,
                    jooqOutputDir.get().asFile.absolutePath,
                    jooqPackage,
                )
            },
        )
        // 이전 패키지로 생성된 코드가 남아 같이 컴파일되지 않게 비우고 생성한다
        doFirst {
            jooqOutputDir.get().asFile.deleteRecursively()
        }
    }

// 생성 코드도 코틀린(KotlinGenerator)이라 kotlin 소스로 등록한다
kotlin.sourceSets.main {
    kotlin.srcDir(generateJooq.map { jooqOutputDir })
}

// 서비스끼리 주고받는 이벤트의 예시. 테스트가 읽는다
tasks.withType<Test> {
    inputs.dir(rootProject.file("../events")).withPathSensitivity(PathSensitivity.RELATIVE)
}

// openapi/openapi.json(API 계약)을 현재 코드 기준으로 다시 쓴다 (Docker 필요)
tasks.register<Test>("updateOpenApi") {
    group = "documentation"
    description = "openapi/openapi.json 을 현재 API로 갱신한다"
    testClassesDirs =
        sourceSets.test
            .get()
            .output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    filter.includeTestsMatching("*OpenApiSpecTests")
    systemProperty("openapi.update", "true")
    outputs.upToDateWhen { false }
    // Docker가 없으면 테스트가 skip되어 스펙을 갱신하지 못한 채 성공으로 끝나므로 실패시킨다
    var updated = false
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
                    updated = result.successfulTestCount > 0
                }
            }
        },
    )
    doLast {
        if (!updated) {
            throw GradleException("openapi/openapi.json 을 갱신하지 못했습니다. Docker를 실행한 뒤 다시 실행하세요.")
        }
    }
}
