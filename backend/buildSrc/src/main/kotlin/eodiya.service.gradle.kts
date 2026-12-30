// 서비스 하나(실행되는 Spring Boot 앱)의 공통 빌드 규칙. 서비스는 이것을 적용하고 자기 의존성만 적는다
plugins {
    id("eodiya.kotlin")
    id("org.springframework.boot")
}

// OpenTelemetry Java 에이전트. 앱 jar에는 넣지 않고 -javaagent 로 붙인다 (bootRun, Docker 이미지)
val otelAgent: Configuration by configurations.creating {
    isTransitive = false
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    // 코틀린 data class 를 JSON 으로 바꾸고 읽는다 (Jackson 3). 기본값, nullable 을 코틀린 방식대로 처리
    implementation("tools.jackson.module:jackson-module-kotlin")
    otelAgent("io.opentelemetry.javaagent:opentelemetry-javaagent:2.34.0")
    implementation("io.micrometer:micrometer-registry-prometheus")
}

// 서비스는 서로의 코드를 가져다 쓰지 않는다. HTTP 와 이벤트로만 만난다 (ADR 0012)
configurations.configureEach {
    withDependencies {
        withType<ProjectDependency>().configureEach {
            require(path == ":common" || path == project.path) { "${project.path} 는 $path 에 의존할 수 없습니다. 같이 쓸 코드는 :common 에 둡니다" }
        }
    }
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
