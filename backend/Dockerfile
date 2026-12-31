# jar는 밖에서 먼저 만든다 (jOOQ 코드 생성에 Docker가 필요해서 이미지 안에서는 빌드하지 않음)
# 서비스마다 같은 Dockerfile 을 쓰고 SERVICE 로 고른다
#   ./gradlew bootJar
#   docker build --build-arg SERVICE=member -t eodiya-member .
#   docker run -p 8090:8090 -e SPRING_DATASOURCE_URL=... eodiya-member

FROM eclipse-temurin:25-jre-alpine AS extract
ARG SERVICE
WORKDIR /app
COPY ${SERVICE}/build/libs/*.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

FROM eclipse-temurin:25-jre-alpine
ARG SERVICE
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=extract /app/extracted/dependencies/ ./
COPY --from=extract /app/extracted/spring-boot-loader/ ./
COPY --from=extract /app/extracted/snapshot-dependencies/ ./
COPY --from=extract /app/extracted/application/ ./
# OpenTelemetry 에이전트(bootJar가 build/otel 에 둔다)와 기본 설정. 트레이스는 OTEL_TRACES_EXPORTER=otlp 로 켠다
COPY ${SERVICE}/build/otel/opentelemetry-javaagent.jar otel-agent.properties ./otel/
# 비워 두어, 로그인 서버를 정하지 않으면 member 가 시작하지 않게 한다 (기본값은 로컬의 가짜 서버)
ENV SSO_ISSUER="" SSO_CLIENT_KEY="" SITE_URL=""
# 마찬가지로, 서비스끼리 쓰는 열쇠를 정하지 않으면 member, room, location 이 시작하지 않는다
ENV INTERNAL_API_KEY=""
# room 이 사진을 둘 버킷. 정하지 않으면 사진 보내기만 꺼진다 (기본값은 로컬 전용)
ENV PHOTO_BUCKET="" PHOTO_ENDPOINT=""
# room 이 신고를 메일로 보낼 주소. 정하지 않으면 신고만 꺼진다 (기본값은 로컬 전용)
ENV REPORT_EMAIL="" MAILPIT_URL=""
ENV OTEL_SERVICE_NAME=${SERVICE}
USER app
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-javaagent:/app/otel/opentelemetry-javaagent.jar", "-Dotel.javaagent.configuration-file=/app/otel/otel-agent.properties", "org.springframework.boot.loader.launch.JarLauncher"]
