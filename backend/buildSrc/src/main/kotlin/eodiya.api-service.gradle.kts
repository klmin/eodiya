// 밖에 API 를 여는 서비스. API 계약(openapi/<서비스>.json)과 이벤트 예시(events/)를 테스트로 확인한다
plugins {
    id("eodiya.service")
}

dependencies {
    implementation(project(":common"))
    testImplementation(testFixtures(project(":common")))
}

// 로컬에서는 compose.yaml 의 PostgreSQL(서비스마다 데이터베이스 하나)과 Redis 를 쓴다. 환경변수를 주면 그것이 이긴다
tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    dependsOn(rootProject.tasks.named("composeUp"))
    mapOf(
        "SPRING_DATASOURCE_URL" to "jdbc:postgresql://localhost:15432/${project.name}",
        "SPRING_DATASOURCE_USERNAME" to "eodiya",
        "SPRING_DATASOURCE_PASSWORD" to "eodiya",
        "SPRING_DATA_REDIS_PORT" to "16379",
    ).filterKeys { System.getenv(it) == null }.forEach { (name, value) -> environment(name, value) }
}

tasks.withType<Test> {
    val spec = rootProject.file("../openapi/${project.name}.json")
    systemProperty("openapi.spec", spec.path)
    // 다른 서비스의 계약이 바뀌었다고 다시 테스트하지 않게 자기 것만 본다
    inputs.files(spec).withPathSensitivity(PathSensitivity.RELATIVE)
    // 서비스끼리 주고받는 이벤트의 예시. 테스트가 읽는다
    inputs.dir(rootProject.file("../events")).withPathSensitivity(PathSensitivity.RELATIVE)
}

// openapi/<서비스>.json(API 계약)을 현재 코드 기준으로 다시 쓴다 (Docker 필요)
tasks.register<Test>("updateOpenApi") {
    group = "documentation"
    description = "openapi/${project.name}.json 을 현재 API로 갱신한다"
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
            throw GradleException("openapi/${project.name}.json 을 갱신하지 못했습니다. Docker를 실행한 뒤 다시 실행하세요.")
        }
    }
}
