plugins {
    id("eodiya.jpa-service")
}

// 로컬에서는 compose.yaml 의 PostgreSQL 을 쓴다
tasks.bootRun {
    environment("SPRING_DATASOURCE_URL", System.getenv("PUSH_DATASOURCE_URL") ?: "jdbc:postgresql://localhost:15432/push")
    environment("SPRING_DATASOURCE_USERNAME", "eodiya")
    environment("SPRING_DATASOURCE_PASSWORD", "eodiya")
}
