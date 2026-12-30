// 서비스마다 폴더가 하나다(member, room, ...). 공통 규칙은 buildSrc 의 eodiya.service 에 있다
plugins {
    id("com.diffplug.spotless")
}

repositories {
    mavenCentral()
}

// 로컬에서 서비스들이 같이 쓰는 PostgreSQL, Redis, Kafka 등. DB 를 쓰는 서비스의 bootRun 이 먼저 부른다
val startContainers =
    tasks.register<Exec>("startContainers") {
        commandLine("docker", "compose", "up", "-d", "--wait")
    }

tasks.register<Exec>("composeUp") {
    group = "application"
    description = "compose.yaml 의 컨테이너를 띄우고 서비스마다의 데이터베이스를 만든다 (Docker 필요)"
    dependsOn(startContainers)
    // 새 서비스가 생겨도 쓰던 볼륨을 지우지 않게, 없는 데이터베이스만 만든다
    commandLine("docker", "compose", "exec", "-T", "postgres")
    args("psql", "-q", "-v", "ON_ERROR_STOP=1", "-U", "eodiya", "-d", "eodiya", "-f", "/docker-entrypoint-initdb.d/databases.sql")
}

// 서비스에 속하지 않는 빌드 스크립트의 포맷
spotless {
    kotlinGradle {
        target("*.gradle.kts", "buildSrc/*.gradle.kts", "buildSrc/src/**/*.gradle.kts")
        ktlint("1.8.0").setEditorConfigPath(file("../.editorconfig"))
    }
}
