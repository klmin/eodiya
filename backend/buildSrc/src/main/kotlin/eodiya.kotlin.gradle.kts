// 모든 모듈의 공통 규칙: 코틀린, 의존성 버전, 테스트, 포맷
// 플러그인 버전은 buildSrc/build.gradle.kts 에 있다
plugins {
    kotlin("jvm")
    // @Component, @Service, @Transactional, @Configuration 등이 붙은 클래스를 open 으로 만든다 (코틀린 클래스는 기본 final -> 프록시 불가)
    kotlin("plugin.spring")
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

// 버전은 Spring Boot 가 정한 것을 쓴다
dependencyManagement {
    imports {
        mavenBom(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES)
    }
}

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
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
