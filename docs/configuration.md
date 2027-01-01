# 설정값

로컬에서 실행할 때는 **넣어야 하는 값이 없다.** 모든 값에 로컬 기본값이 있다.
운영처럼 다른 환경에 띄울 때 바꿔야 하는 값만 아래 표의 "운영" 열을 보고 넣는다.

## 어디에 넣나

| 대상 | 로컬 파일 (커밋 안 함) | 예시 파일 | 우선순위 |
|---|---|---|---|
| backend | `backend/.env` | `backend/.env.example` | OS 환경변수 > `backend/.env` > `application.yml` 기본값 |
| frontend | `frontend/.env.local` | `frontend/.env.example` | OS 환경변수 > `.env.local` |
| 루트 `compose.yaml` | `.env` (루트) | `.env.example` | 셸 환경변수 > `.env` |
| 운영 (`infra/prod/compose.yaml`) | 없음. SSM Parameter Store 의 `/eodiya/prod/` ([infra/aws](../infra/aws/README.md)) | - | 배포할 때 서버가 받는다 |
| 모니터링 스택 | `infra/observability/.env` | `infra/observability/.env.example` | 셸 환경변수 > `.env` |

- `.env` 파일은 모두 `.gitignore`에 들어 있다. 비밀번호, 키는 예시 파일에 넣지 않는다.
- Docker, k8s 같은 배포 환경에서는 파일 대신 **환경변수**(compose `environment`, k8s ConfigMap/Secret)로 넣는다.

### backend/.env 주의

Spring이 `backend/.env`를 properties 파일로 읽는다 (`application.yml`의 `spring.config.import`).

- 아래 표의 대문자 변수(`MANAGEMENT_PORT` 등)는 그대로 쓴다.
- Spring 표준 설정은 **점 표기**로 쓴다. 예: `spring.datasource.url=...`
  `SPRING_DATASOURCE_URL` 같은 대문자 형식은 OS 환경변수에서만 동작하고 `.env` 파일에서는 동작하지 않는다.
- 작업 디렉터리가 `backend/`일 때 읽는다. `./gradlew bootRun`, IntelliJ 실행 설정(`.run/`)은 모두 `backend/`에서 돈다.
- Docker 이미지 안에는 `.env`가 없으니 영향이 없다.

## gateway

| 변수 | 기본값 | 로컬 | 운영 | 설명 |
|---|---|---|---|---|
| `MEMBER_URL` | http://localhost:8090 | - | **필수** | 계정 요청을 넘기고 신원을 물어볼 member 의 주소. 경로 없이 `http://host:port` |
| `ROOM_URL` | http://localhost:8120 | - | **필수** | 방과 대화 요청을 넘길 room 의 주소 |
| `PUSH_URL` | http://localhost:8100 | - | **필수** | 푸시 구독 요청을 넘길 push 의 주소 |
| `LOCATION_URL` | http://localhost:8110 | - | **필수** | 위치 요청과 WebSocket 을 넘길 location 의 주소 |
| `SERVER_PORT` | 8080 | - | 선택 | nginx 가 붙는 포트. nginx 는 내부망에서 붙어야 한다(접속 주소를 믿는 기준) |
| `MANAGEMENT_PORT` | 8081 | - | 선택 | Actuator. 외부에 열지 않는다 |

`OTEL_*`, `LOG_*`, `JAVA_TOOL_OPTIONS` 는 아래 member 와 같다.

## member

| 변수 | 기본값 | 로컬 | 운영 | 설명 |
|---|---|---|---|---|
| `SPRING_DATASOURCE_URL` | (없음) | 불필요 | **필수** | 예: `jdbc:postgresql://db:5432/member`. 로컬은 `bootRun` 이 넣어 준다 |
| `SPRING_DATASOURCE_USERNAME` | (없음) | 불필요 | **필수** | |
| `SPRING_DATASOURCE_PASSWORD` | (없음) | 불필요 | **필수 (비밀)** | Secret으로 넣는다 |
| `SPRING_DATA_REDIS_HOST` | localhost | 불필요 | **필수** | 로그인 세션을 두는 Redis. 로컬은 `bootRun` 이 넣어 준다. 비밀번호가 있으면 `SPRING_DATA_REDIS_PASSWORD` |
| `KAFKA_BOOTSTRAP_SERVERS` | localhost:9092 | 불필요 | **필수** | 서비스 사이의 이벤트([events/](../events/README.md)). 닿지 않는 동안의 이벤트는 다시 붙으면 간다 |
| `SESSION_COOKIE_SECURE` | true | 사파리로 http://localhost 를 보거나, 앱 에뮬레이터에서 http 로 붙을 때만 false | true 유지 | 세션 쿠키를 https 에서만 보낸다 |
| `SSO_ISSUER` | http://localhost:8099/eodiya | - | **필수** | 로그인 서버(OIDC)의 주소. 기본값은 `compose.yaml` 의 가짜 서버. 이미지에서는 비어 있어 정하지 않으면 시작하지 않는다(아래 둘도 같다) |
| `SSO_CLIENT_ID` | eodiya | - | - | 로그인 서버에 등록한 이름 |
| `SSO_CLIENT_KEY` | random | - | **필수 (비밀)** | 로그인 서버에 이 서비스임을 증명하는 RSA 개인키. PKCS#8 DER 을 base64 로 적은 한 줄. `random` 이면 뜰 때 만든다. 만드는 법은 `infra/aws/setup.sh` |
| `SITE_URL` | http://localhost:3000 | 프론트 포트가 다를 때만 | **필수** | 브라우저가 보는 이 서비스의 주소. 로그인하고 돌아올 곳을 정한다. 로그인 서버에 등록한 주소와 같아야 한다 |
| `OPERATOR_ACCOUNTS` | (없음) | 루트 `compose.yaml` 은 `operator` | 권장 | 운영 화면을 쓸 사람의 로그인 서버 계정 번호. 여럿이면 쉼표로 잇는다. 비우면 아무도 쓸 수 없다. 번호는 내 계정에서 받은 내 정보 파일에 있다 |
| `INTERNAL_API_KEY` | local-only | - | **필수 (비밀)** | room 이 `/internal` 을 부를 때 내는 열쇠. room, location 과 같은 값. 이미지에서는 비어 있어 정하지 않으면 시작하지 않는다. 예: `openssl rand -hex 32` |
| `RATE_LIMIT_ENABLED` | true | - | true 유지 | 로그인 등의 횟수 제한. 루트 `compose.yaml` 은 E2E 때문에 끈다 |
| `SERVER_PORT` | 8090 | - | 선택 | API 포트. gateway 만 붙는다. 외부에 열지 않는다 |
| `MANAGEMENT_PORT` | 8091 | - | 선택 | Actuator(health, prometheus). 외부에 열지 않는다 |
| `API_DOCS_ENABLED` | true | - | **false 권장** | Swagger UI, `/v3/api-docs` |
| `OTEL_SERVICE_NAME` | 서비스 이름 | - | - | 트레이스에 붙는 이름. `bootRun` 과 이미지가 넣어 준다 |
| `OTEL_TRACES_EXPORTER` | none | 모니터링 쓸 때 `otlp` | 수집기가 있으면 `otlp` | 에이전트의 트레이스 전송 여부 |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | http://localhost:4318 | - | 수집기 주소 | OTLP HTTP. 경로(`/v1/traces`) 없이 |
| `OTEL_TRACES_SAMPLER_ARG` | 1.0 | - | 선택 (예: 0.1) | 트레이스를 만들 요청 비율 |
| `OTEL_RESOURCE_ATTRIBUTES` | deployment.environment=local | - | 권장 (예: `deployment.environment=prod`) | 트레이스에 붙는 속성 |
| `LOG_CONSOLE_FORMAT` | (없음) | - | 수집기가 컨테이너 로그를 읽으면 `logstash` | 콘솔 로그 형식. 비우면 텍스트, `logstash`/`ecs`면 한 줄 JSON (traceId 포함) |
| `LOG_FILE` | (없음) | 모니터링 쓸 때 `logs/${spring.application.name}.log` | 보통 불필요 | 지정하면 JSON 로그 파일. 앱이 호스트에서 돌 때 Alloy가 파일을 읽는 방식 |
| `JAVA_TOOL_OPTIONS` | (없음) | - | 선택 | JVM 옵션. 이미지에는 `-XX:MaxRAMPercentage=75`가 들어 있다 |

헬스체크: `http://<host>:<MANAGEMENT_PORT>/actuator/health` (liveness, readiness 그룹 포함)

`OTEL_*`는 Spring이 아니라 OpenTelemetry Java 에이전트가 읽는다. 기본값은 `backend/otel-agent.properties`에 있고 환경변수가 이긴다.
에이전트는 `backend/.env`를 읽지 않지만, `./gradlew bootRun`은 `.env`의 `OTEL_*` 줄을 환경변수로 넘겨 준다.
그 밖의 에이전트 설정은 [에이전트 설정 문서](https://opentelemetry.io/docs/zero-code/java/agent/configuration/) 참고.

## room

| 변수 | 기본값 | 로컬 | 운영 | 설명 |
|---|---|---|---|---|
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | (없음) | 불필요 | **필수** (비밀번호는 비밀) | member 와 다른 데이터베이스를 쓴다. 로컬은 `bootRun` 이 넣어 준다 |
| `SPRING_DATA_REDIS_HOST` | localhost | 불필요 | **필수** | 횟수 제한. member 와 같은 서버여도 된다(2번을 쓴다) |
| `KAFKA_BOOTSTRAP_SERVERS` | localhost:9092 | 불필요 | **필수** | 회원 이벤트를 받고 방 이벤트의 토픽을 만든다 |
| `MEMBER_URL` | http://localhost:8090 | - | **필수** | 신원의 공개키를 받고, 이름의 사본이 아직 없는 회원을 묻는 곳 |
| `INTERNAL_API_KEY` | local-only | - | **필수 (비밀)** | member, location 과 같은 값 |
| `PHOTO_BUCKET` | photos | 불필요 | 권장 | 사진을 둘 S3 버킷. 이미지에서는 비어 있고, 비우면 사진 보내기만 꺼진다. 공개하지 않고 버전 관리를 끈다. 권한은 키 대신 EC2 의 IAM 역할(`s3:PutObject`, `s3:GetObject`, `s3:DeleteObject`, 버킷의 `s3:ListBucket`)로 준다 |
| `PHOTO_ENDPOINT` | http://localhost:19090 | 불필요 | 비워 둔다 | 로컬의 S3 흉내 주소. 넣으면 가짜 자격 증명을 쓴다. 이미지에서는 비어 있다 |
| `REPORT_EMAIL` | help@klmin.dev | - | 권장 | 신고를 메일로 받을 주소. 이미지에서는 비어 있고, 비우면 신고만 꺼진다. SES 에서 이 주소를 인증해야 한다. 권한은 키 대신 EC2 의 IAM 역할(`ses:SendEmail`)로 준다 |
| `MAILPIT_URL` | http://localhost:8025 | - | 비워 둔다 | 신고 메일을 밖으로 보내지 않고 모아 보여 주는 곳. 이미지에서는 비어 있고, 비우면 SES 로 보낸다 |
| `AWS_REGION` | (없음) | - | 필요할 수 있음 | 버킷과 SES 의 리전. EC2 에서는 인스턴스 리전을 자동으로 쓴다 |
| `RATE_LIMIT_ENABLED` | true | - | true 유지 | member 와 같다 |
| `SERVER_PORT` | 8120 | - | 선택 | API 포트. gateway 와 location 만 붙는다. 외부에 열지 않는다 |
| `MANAGEMENT_PORT` | 8121 | - | 선택 | Actuator. 외부에 열지 않는다 |

`API_DOCS_ENABLED`, `OTEL_*`, `LOG_*`, `JAVA_TOOL_OPTIONS` 는 member 와 같다.

## push

| 변수 | 기본값 | 로컬 | 운영 | 설명 |
|---|---|---|---|---|
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | (없음) | 불필요 | **필수** (비밀번호는 비밀) | member, room 과 다른 데이터베이스를 쓴다. 로컬은 `bootRun` 이 넣어 준다 |
| `KAFKA_BOOTSTRAP_SERVERS` | localhost:9092 | 불필요 | **필수** | 새 메시지와 로그인 끝남을 받는다 |
| `MEMBER_URL` | http://localhost:8090 | - | **필수** | 신원의 서명을 확인할 공개키를 받는 곳 |
| `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY` | (없음) | 알림을 볼 때 | 권장 (개인키는 **비밀**) | 새 메시지 푸시 알림의 서버 키. `npx web-push generate-vapid-keys` 로 한 번 만든다. 없으면 알림을 끈다. 바꾸면 모두 다시 켜야 한다 |
| `VAPID_SUBJECT` | (없음) | 위와 같음 | 키가 있으면 **필수** | 푸시 서비스가 연락할 곳. `mailto:` 나 `https://` 로 시작한다 |
| `SERVER_PORT` | 8100 | - | 선택 | API 포트. gateway 만 붙는다. 외부에 열지 않는다 |
| `MANAGEMENT_PORT` | 8101 | - | 선택 | Actuator. 외부에 열지 않는다 |

`API_DOCS_ENABLED`, `OTEL_*`, `LOG_*`, `JAVA_TOOL_OPTIONS` 는 member 와 같다.

## location

| 변수 | 기본값 | 로컬 | 운영 | 설명 |
|---|---|---|---|---|
| `SPRING_DATA_REDIS_HOST` | localhost | 불필요 | **필수** | 현재 위치와 공유 상태. member 와 같은 서버여도 된다(1번을 쓴다) |
| `KAFKA_BOOTSTRAP_SERVERS` | localhost:9092 | 불필요 | **필수** | 참여·나감, 새 메시지, 로그인 끝남을 받는다. 닿지 않으면 화면의 새 메시지 신호가 멈춘다 |
| `MEMBER_URL` | http://localhost:8090 | - | **필수** | 신원의 공개키를 받는 곳 |
| `ROOM_URL` | http://localhost:8120 | - | **필수** | 방에 누가 있는지 묻고 도착을 알리는 곳 |
| `INTERNAL_API_KEY` | local-only | - | **필수 (비밀)** | member, room 과 같은 값 |
| `KAKAO_REST_API_KEY` | (없음) | 장소를 볼 때 | 권장 (비밀) | 중간 지점 주변의 맛집·카페·지하철역과 약속 장소 찾기(카카오 로컬 API). 없으면 날씨만 나온다 |
| `RATE_LIMIT_ENABLED` | true | - | true 유지 | member 와 같다 |
| `SERVER_PORT` | 8110 | - | 선택 | API 와 WebSocket 포트. gateway 만 붙는다. 외부에 열지 않는다 |
| `MANAGEMENT_PORT` | 8111 | - | 선택 | Actuator. 외부에 열지 않는다 |

`API_DOCS_ENABLED`, `OTEL_*`, `LOG_*`, `JAVA_TOOL_OPTIONS` 는 member 와 같다.

## 이벤트 (infra/events)

`outbox` 표를 읽어 Kafka 로 보내는 Debezium 은 `outbox` 가 있는 데이터베이스(member, room)마다 하나씩 띄운다. 설정은 `infra/events/debezium.properties` 를 같이 쓰고, 아래 값만 환경변수로 받는다. 로컬은 compose 가 넣어 준다.

| 변수 | 기본값 | 설명 |
|---|---|---|
| `OUTBOX_DB_HOST`, `OUTBOX_DB_PORT`, `OUTBOX_DB_NAME` | 포트만 5432 | 서비스의 데이터베이스. 이름(`member`, `room`)이 복제 슬롯과 심박 토픽의 이름에도 들어간다 |
| `OUTBOX_DB_USER`, `OUTBOX_DB_PASSWORD` | (없음) | 복제 권한(`REPLICATION`)과 `outbox` 읽기 권한이 있는 계정 (**비밀**) |
| `KAFKA_BOOTSTRAP_SERVERS` | (없음) | |

PostgreSQL 은 `wal_level=logical` 로 띄우고 `max_slot_wal_keep_size` 로 상한을 둔다. 상한을 넘으면 복제 슬롯이 끊겨 그동안의 이벤트를 잃는다.

member 의 슬롯이 끊겼다면 슬롯을 다시 만든 뒤(Debezium 이 붙으면서 만든다) 탈퇴를 다시 알린다. 놓치면 탈퇴한 사람이 방에 남는다. 이미 처리한 것이 다시 가도 괜찮다.

```sql
-- member 데이터베이스에서
insert into outbox (id, aggregatetype, aggregateid, type, payload)
select gen_random_uuid(), 'member', id, 'member-withdrawn.v1', json_build_object('memberId', id)
from members where withdrawn_at is not null;
```

## frontend

| 변수 | 기본값 | 로컬 | 운영 | 설명 |
|---|---|---|---|---|
| `DEV_BACKEND_URL` | http://localhost:8080 | 백엔드 포트가 다를 때만 (`.env.local`) | - | 개발 서버(`npm run dev`), `vite preview`가 `/api`를 넘길 주소. `vite.config.ts`에서만 읽는다 |
| `BACKEND_URL` | http://gateway:8080 | - | **필수** | Docker 이미지(nginx)가 `/api`를 넘길 gateway 주소. 경로 없이 `http://host:port`. k8s에서는 FQDN(`backend.<ns>.svc.cluster.local`). 컨테이너 시작 때 읽으므로 이미지를 다시 빌드할 필요 없음 |

프론트는 정적 파일이라 브라우저 코드에서 읽는 값(`VITE_` 접두사)은 빌드할 때 고정된다. 누구나 볼 수 있으므로 비밀값은 넣지 않는다.
Docker 이미지는 3000 포트로 연다(`frontend/nginx/default.conf.template`).

## 루트 compose.yaml (전체 스택 로컬 확인, E2E)

| 변수 | 기본값 | 설명 |
|---|---|---|
| `BACKEND_PORT` | 8080 | 호스트에 여는 gateway 포트 |
| `FRONTEND_PORT` | 3000 | 호스트에 여는 프론트 포트 |
| `MAILPIT_PORT` | 8025 | 호스트에 여는 Mailpit(신고 메일 확인) 포트 |
| `KAKAO_REST_API_KEY` | (없음) | 주변 장소 검색 (비밀) |
| `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT` | (없음) | 새 메시지 푸시 알림 (개인키는 비밀) |
| `POSTGRES_DB` | app | 이 스택 안 PostgreSQL 의 관리용 데이터베이스. 서비스의 것은 따로 만든다 |
| `POSTGRES_USER` | app | |
| `POSTGRES_PASSWORD` | app | 로컬 전용 |

## 앱 (frontend/capacitor.config.ts)

실행할 때가 아니라 `npx cap sync` 할 때 읽어 앱에 넣는다.

| 변수 | 기본값 | 설명 |
|---|---|---|
| `APP_URL` | (없음, **필수**) | 앱이 여는 웹 주소. `http://` 는 개발할 때만 쓴다 |
| `SSO_HOST` | auth.klmin.dev | 앱 안에서 열 로그인 서버의 호스트. 다른 주소는 앱 밖의 브라우저로 열린다 |

## 모니터링 스택 (infra/observability)

변수와 사용법은 [infra/observability/README.md](../infra/observability/README.md) 참고.
앱 쪽에서 켤 것: `OTEL_TRACES_EXPORTER=otlp`, `LOG_FILE=logs/${spring.application.name}.log`.

## 환경별 요약

| | 백엔드 서비스 | frontend |
|---|---|---|
| 로컬 (`bootRun`, `npm run dev`) | 없음 | 없음 |
| 루트 compose | compose가 넣어 줌 (`.env`로 포트, DB 계정만 변경) | compose가 넣어 줌 |
| 운영 | gateway: `MEMBER_URL`, `ROOM_URL`, `PUSH_URL`, `LOCATION_URL`. location: `SPRING_DATA_REDIS_HOST`, `KAFKA_BOOTSTRAP_SERVERS`, `MEMBER_URL`, `ROOM_URL`, `INTERNAL_API_KEY`, `KAKAO_REST_API_KEY`. push: `SPRING_DATASOURCE_*`, `KAFKA_BOOTSTRAP_SERVERS`, `MEMBER_URL`, `VAPID_*`. room: `SPRING_DATASOURCE_*`, `SPRING_DATA_REDIS_HOST`, `KAFKA_BOOTSTRAP_SERVERS`, `MEMBER_URL`, `INTERNAL_API_KEY`, `PHOTO_BUCKET`. member: `SPRING_DATASOURCE_*`, `INTERNAL_API_KEY`, `SSO_ISSUER`, `SSO_CLIENT_KEY`, `SITE_URL`, `API_DOCS_ENABLED=false`, `OTEL_RESOURCE_ATTRIBUTES` (+ 모니터링 쓰면 `OTEL_TRACES_EXPORTER=otlp`, `OTEL_EXPORTER_OTLP_ENDPOINT`, `LOG_CONSOLE_FORMAT=logstash`) | `BACKEND_URL` (nginx 이미지) |

### 로그는 어떻게 남나

- 앱은 항상 콘솔(표준출력)에 로그를 쓴다. Docker는 이걸 그대로 모으므로 `docker compose logs room`로 볼 수 있다.
- 로그 수집기(Loki 등)로 보낼 때는 콘솔을 JSON으로 바꾼다: `LOG_CONSOLE_FORMAT=logstash`. Docker, k8s 모두 이 방식이 일반적이다.
- `LOG_FILE`은 앱을 호스트에서 직접 띄우고 `infra/observability`의 Alloy가 파일을 읽는 로컬 구성용이다.
