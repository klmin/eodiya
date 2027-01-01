# backend

Spring Boot 4.2 / Kotlin 2.4 (JDK 25) / Gradle(Kotlin DSL) / PostgreSQL / Flyway

자바 버전과 다른 점은 [docs/kotlin-vs-java.md](../docs/kotlin-vs-java.md).

## 서비스

서비스마다 폴더가 하나다 ([ADR 0012](../docs/adr/0012-service-split.md)).

| 폴더 | 내용 |
|---|---|
| `gateway/` | 밖에서 들어온 `/api` 요청을 서비스로 나눠 보낸다. Spring Cloud Gateway. DB 가 없다 |
| `common/` | API 서비스들이 같이 쓰는 기술 코드와 테스트 규칙. 혼자 실행되지 않는다 |
| `member/` | 가입, 로그인 세션, 계정. 다른 서비스가 믿는 신원을 내준다 |
| `room/` | 방, 초대, 대화, 안 읽은 수. 회원의 이름은 이벤트로 받은 사본을 쓴다 |
| `push/` | 기기의 알림 구독과 보내기. 새 메시지, 다가온 약속, 로그인 끝남을 이벤트로 받는다 |
| `location/` | 위치 공유, 실시간 연결, 도착, 중간 지점과 주변. 표가 없고 Redis 만 쓴다 |
| `buildSrc/` | 공통 빌드 규칙과 플러그인 버전. 서비스의 `build.gradle.kts` 에는 그 서비스의 의존성만 적는다 |

`.env`, `compose.yaml`, `Dockerfile`, `otel-agent.properties` 는 서비스들이 같이 쓴다. `./gradlew` 명령은 모두 `backend/` 에서 돌린다.
서비스 하나만 돌리려면 이름을 붙인다: `./gradlew :room:build`

## 패키지 구조

기능(feature)별로 패키지를 나누고, 기능 안에서 헥사고날 구조를 따른다.

```
com.klmin.eodiya
├── room/                       # 기능 하나
│   ├── domain/                 # 도메인 모델, 규칙 (Spring/JPA 의존 X)
│   ├── application/
│   │   ├── port/in/            # 유스케이스 인터페이스
│   │   ├── port/out/           # 외부 의존 포트 (저장소 등)
│   │   └── service/            # 유스케이스 구현, 트랜잭션
│   └── adapter/
│       ├── in/web/             # 컨트롤러, 요청/응답 DTO
│       └── out/persistence/    # JPA 엔티티, 리포지토리, 포트 구현
└── common/                     # 기능 공통 (예외, 전역 예외 처리, 설정)
```

규칙은 `ArchitectureTest`(ArchUnit)가 빌드 때 검사한다.

- 기능 안에서는 `adapter -> application -> domain` 방향만 허용
- 컨트롤러는 `port.in`만 사용 (서비스, `port.out` 직접 참조 X)
- 다른 기능은 그 기능의 `application.port.in`과 `domain`으로만 접근
- `common`은 특정 기능을 참조하지 않음

## 실행 / 빌드

```bash
./gradlew bootRun --parallel # 서비스를 모두 띄운다. http://localhost:8080 (gateway)
                             # compose.yaml의 PostgreSQL, Redis, Kafka, Debezium 을 먼저 띄운다 (Docker 필요). 서비스를 꺼도 남는다
./gradlew :member:bootTestRun # Testcontainers로 DB 띄워서 실행
./gradlew build         # 테스트 + ArchUnit + ktlint 포맷 검사
./gradlew spotlessApply # ktlint 포맷 자동 수정 (규칙은 루트 .editorconfig)
```

빌드에는 Docker가 필요하다. jOOQ 코드를 만들 때 임시 PostgreSQL 컨테이너를 쓰기 때문이다([JPA와 jOOQ](#jpa와-jooq)).
jOOQ 코드가 이미 생성돼 있으면 Docker가 꺼져 있어도 빌드되고, DB가 필요한 테스트만 skip된다. CI에서는 항상 돈다.

## DB 설정

로컬에서는 `application.yml`에 datasource 설정이 없다.
`bootRun`이 `compose.yaml`의 접속 정보를 환경변수로 넣는다(`eodiya.api-service.gradle.kts`). 같은 환경변수를 직접 주면 그것을 쓴다.
PostgreSQL 한 대에 서비스마다 데이터베이스를 따로 둔다(`infra/postgres/databases.sql`).

로컬에서 기본값을 바꾸려면 `backend/.env`를 만든다 (`.env.example` 참고). 없으면 무시한다.

운영(jar 실행)에서는 환경변수로 넣는다. 전체 목록은 [docs/configuration.md](../docs/configuration.md).

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://<host>:5432/<db>
SPRING_DATASOURCE_USERNAME=<user>
SPRING_DATASOURCE_PASSWORD=<password>
```

스키마는 Flyway(`<서비스>/src/main/resources/db/migration`)로만 바꾼다. `ddl-auto`는 `validate`.

## 도메인 모델과 JPA 엔티티

도메인 모델(`Room`)과 JPA 엔티티(`RoomJpaEntity`)를 나눈다. 도메인은 JPA를 모르고, 변환은 영속성 어댑터에서만 한다.

수정은 이렇게 흐른다 (`RoomService.join`, `RoomPersistenceAdapter.update`).

1. 서비스(트랜잭션 안)가 포트로 도메인 모델을 조회한다
2. 도메인 메서드(`Room.join`)로 바꾼다. 검증은 도메인이 한다
3. `SaveRoomPort.update`로 넘기면 어댑터가 영속 상태의 엔티티에 값을 옮긴다
4. `save()` 없이 커밋 때 더티 체킹으로 UPDATE 된다. 엔티티는 1차 캐시에 있어서 SELECT가 다시 나가지 않는다

도메인 객체를 바꾸는 것만으로는 저장되지 않는다. 엔티티로 옮기는 3번이 꼭 필요하다.

### 동시 수정

샘플에는 동시 수정 충돌 처리가 없다. 두 사람이 같은 항목을 고치면 나중에 저장한 쪽이 이긴다.
여러 사람이 같은 데이터를 함께 편집하는 기능(문서, 재고, 결재 등)이면 낙관적 락을 넣는다.

1. 테이블에 `version` 컬럼(마이그레이션), 엔티티에 `@Version`
2. 도메인 모델, 응답 DTO, 수정 요청에 `version`을 싣는다 (수정 화면이 받은 값을 그대로 돌려보낸다)
3. 어댑터에서 요청의 version과 엔티티의 version이 다르면 충돌 예외를 던지고, 전역 핸들러에서 409로 바꾼다

엔티티에 `@Version`만 붙이면 같은 순간에 겹친 저장만 막고, "화면을 열어 둔 사이 다른 사람이 저장한" 경우는 막지 못한다.

## 목록 페이징

- 목록(`GET /api/rooms`)은 커서 페이징이다. `WHERE id < 커서 ORDER BY id DESC LIMIT size+1`로 읽어서 OFFSET 없이 PK 인덱스로 바로 찾아간다. 데이터가 많아도 뒤 페이지가 느려지지 않고, 중간에 항목이 추가돼도 중복/누락이 없다.
- 한 개 더 읽어서 다음 페이지가 있는지 판단하므로 count 쿼리가 없다.
- 커서는 마지막 방의 id 다. UUIDv7 이라 id 순서가 만든 순서와 같다.

## JPA와 jOOQ

- 저장/수정(도메인 모델 단위)은 JPA, 검색이나 통계 같은 조회는 jOOQ로 한다.
- 둘 다 `adapter/out/persistence`에서만 쓴다. 같은 DataSource와 트랜잭션을 쓰므로 섞어 써도 된다.

jOOQ 코드는 커밋하지 않고 빌드할 때 만든다.

1. `generateJooq` 태스크가 임시 PostgreSQL 컨테이너를 띄우고
2. Flyway 마이그레이션을 적용한 뒤
3. 그 스키마로 `room/build/generated-sources/jooq`에 코틀린 코드를 생성한다 (`KotlinGenerator`, 패키지 `com.klmin.eodiya.common.jooq`). NOT NULL 컬럼은 non-null 타입이 된다.

`compileKotlin` 전에 자동으로 돌고, 마이그레이션 파일이 바뀌지 않으면 건너뛴다.
처음 빌드할 때, 마이그레이션을 추가한 직후, `clean` 뒤에는 Docker가 필요하다. 직접 돌릴 때는 `./gradlew generateJooq`.
생성 로직은 `room/src/jooqCodegen/kotlin/codegen/JooqCodegen.kt`. 테이블 참조는 `com.klmin.eodiya.common.jooq.tables.references.MEMBERS`.

## 모니터링

- 메트릭: Micrometer. 관리 포트(gateway 8081, member 8091, push 8101, location 8111, room 8121)의 `/actuator/prometheus`. 커스텀 지표도 `MeterRegistry`로 남긴다
- 트레이스: OpenTelemetry Java 에이전트(`-javaagent`)가 HTTP, JDBC, Hibernate, Spring Data 구간을 코드 수정 없이 span으로 만든다.
  `bootRun`과 Docker 이미지에 붙어 있고 설정은 `otel-agent.properties`. `OTEL_TRACES_EXPORTER=otlp`면 OTLP로 전송.
  메트릭 exemplar에는 `OpenTelemetrySpanContext`가 에이전트의 트레이스 id를 넣는다. 에이전트 메트릭, 로그 전송은 꺼 두었다(Micrometer와 중복)
  IDE에서 `MemberApplication` 등을 직접 실행하면 에이전트가 없어서 트레이스가 생기지 않는다. 필요하면 `bootRun`으로 돌린다
- 로그: 기본은 콘솔 텍스트. `LOG_CONSOLE_FORMAT=logstash`면 콘솔을 JSON으로 (Docker, k8s 수집용), `LOG_FILE`을 주면 JSON 파일로도 남김. 둘 다 traceId 포함

스택 띄우는 법과 변수는 [infra/observability](../infra/observability/README.md).

## 인증

무엇이 어디에 있는지는 [docs/authentication.md](../docs/authentication.md).
인증 정보는 adapter.in에서 꺼내 Command에 사용자 id로 넘기고, 서비스와 도메인은 Spring Security를 모른다 (`ArchitectureTest`가 검사).

## API 문서

- Swagger UI: http://localhost:8090/swagger-ui.html (member 에 바로 붙는다. gateway 는 `/api` 만 넘긴다)
- push 는 http://localhost:8100/swagger-ui.html, location 은 http://localhost:8110/swagger-ui.html, room 은 http://localhost:8120/swagger-ui.html
- 스펙: http://localhost:8090/v3/api-docs (운영에서 끄려면 `API_DOCS_ENABLED=false`)

`openapi/<서비스>.json`(저장소 루트)은 프론트 타입 생성에 쓰는 API 계약 파일이다.
API를 바꾸면 `./gradlew updateOpenApi`로 갱신해서 같이 커밋한다. 갱신하지 않으면 `OpenApiSpecTests`가 실패한다.

## Docker

jOOQ 코드 생성에 Docker가 필요해서 jar는 이미지 밖에서 만든다.

```bash
./gradlew bootJar
docker build --build-arg SERVICE=member -t eodiya-member .
docker run -p 8090:8090 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://<host>:5432/<db> \
  -e SPRING_DATASOURCE_USERNAME=<user> \
  -e SPRING_DATASOURCE_PASSWORD=<password> \
  eodiya-member
```

## 샘플 API

- `POST /api/session`, `DELETE /api/session` - 로그인, 로그아웃. 둘 다 로그인 서버의 어디로 갈지(`url`) 준다. 돌아오는 곳은 `GET /api/login/sso/callback`
- `GET /api/me`, `PUT /api/me/nickname`, `POST /api/me/withdrawal` - 로그인한 회원, 닉네임 바꾸기, 탈퇴
- `DELETE /api/me/other-sessions` - 다른 기기 모두 로그아웃
- `PUT /api/rooms/{id}/owner` - 방장 넘기기 (방장만)
- `POST /api/rooms`, `GET /api/rooms?cursor=&size=20`, `GET /api/rooms/{id}` - 방 만들기, 내 방 목록(최근에 대화한 순서, 마지막 메시지와 함께), 조회 (참여자가 아니면 404)
- `PATCH`·`DELETE /api/rooms/{id}`, `POST /api/rooms/{id}/invite-code` - 이름 바꾸기, 방 없애기, 초대 링크 새로 만들기 (방장만)
- `PUT /api/rooms/{id}/notifications` - 나에게 오는 이 방의 알림 끄기·켜기
- `DELETE /api/rooms/{id}/participants/me` - 나가기 (방장이 나가면 다음 사람이 방장)
- `GET /api/rooms/{id}/messages?before=&after=&size=50`, `POST /api/rooms/{id}/messages`, `DELETE /api/rooms/{id}/messages/{seq}` - 대화 읽기, 보내기(`replyToSeq` 를 주면 답장, 같은 `requestId` 로 다시 보내면 하나만 남는다), 내 메시지 지우기
- `GET /api/rooms/{id}/notice`, `PUT·DELETE /api/rooms/{id}/messages/{seq}/notice` - 공지 보기, 걸기·내리기
- `PUT /api/rooms/{id}/messages/{seq}` - 내가 보낸 글 고치기 (보낸 지 15분 안에, 지났으면 409)
- `PUT·DELETE /api/rooms/{id}/messages/{seq}/reaction` - 메시지에 반응하기(하나를 고른다), 거두기
- `POST /api/rooms/{id}/photos`(본문은 JPEG), `GET /api/rooms/{id}/messages/{seq}/photo` - 사진 보내기, 보기
- `GET`·`PUT`·`DELETE /api/rooms/{id}/appointment` - 방의 약속 보기, 정하기·바꾸기, 취소 (참여자 누구나). `PUT /api/rooms/{id}/appointment/answer` - 가는지 답하기 (본 약속이 바뀌었으면 409). `POST /api/rooms/{id}/appointment/skip` - 되풀이하는 약속의 이번 것만 건너뛰기
- `GET`·`POST /api/rooms/{id}/poll` - 방에서 하고 있는 투표 보기, 열기. `PUT /api/rooms/{id}/poll/{pollId}/vote` - 고르기(여러 개). `DELETE /api/rooms/{id}/poll/{pollId}` - 마치고 결과를 방에 남기기 (참여자 누구나)
- `POST /api/rooms/{id}/messages/{seq}/report`, `/participants/{memberId}/report` - 운영자에게 신고하기. 메일로 간다 (로컬은 http://localhost:8025)
- `GET /api/me/blocks?cursor=&size=20`, `PUT`·`DELETE /api/me/blocks/{memberId}` - 차단한 사람 목록, 차단하기·풀기
- `GET /api/rooms/{id}/live`, `PUT`·`DELETE /api/rooms/{id}/sharing` - 방의 현재 상태, 이 방에서 위치 공유 켜기·끄기
- `GET /api/me/sharings`, `PUT /api/me/location` - 켜 둔 공유 목록, 위치 보내기 (켠 방이 없으면 409)
- `/api/ws/rooms/{id}` - 방의 현재 상태를 받는 WebSocket
- `GET /api/invitations/{code}`, `POST /api/invitations/{code}/participants` - 초대 확인, 참여

오류는 Problem Details(`application/problem+json`)로 응답하고, 입력값 검증 실패 시 `errors`에 필드별 메시지가 들어간다.

```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "입력값을 확인해 주세요.",
  "errors": [{ "field": "name", "message": "must not be blank" }]
}
```
