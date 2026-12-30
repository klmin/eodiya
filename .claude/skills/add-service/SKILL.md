---
name: add-service
description: backend/ 에 새 서비스(따로 배포하는 Spring Boot 앱)를 더하거나 기존 서비스에서 기능을 떼어낼 때 빠뜨리기 쉬운 곳의 순서와 목록. 서비스 안에 기능만 더할 때는 add-backend-usecase 를 쓴다.
---

# 새 서비스 추가

먼저 정말 따로여야 하는지 본다. 한 트랜잭션으로 함께 바뀌어야 하면 나누지 않는다(ADR 0012 의 1번). 나누기로 했으면 ADR 0012 의 표에 맡는 것, 데이터, 이벤트를 먼저 적는다.

참고 구현: 표가 있고 이벤트를 주고받으면 `room`, 받기만 하면 `push`, Redis 만 쓰면 `location`.

## 1. 모듈

- `backend/settings.gradle.kts` 의 `include`
- `backend/<서비스>/build.gradle.kts`: 표가 있으면 `eodiya.jpa-service`, 없으면 `eodiya.api-service`
- `<이름>Application.kt`, `application.yml`(가까운 서비스 것을 옮긴다). 포트는 이미 쓰는 것 다음 십의 자리(API `81x0`, 관리 `81x1`), Redis 는 다음 번호
- 테스트: `ArchitectureTest`, `OpenApiSpecTests`, `TestcontainersConfiguration`. 신원은 `FakeMemberService.token` 으로 만든다

## 2. 데이터

- 표가 있으면 `infra/postgres/databases.sql` 의 배열에 이름을 더하고 `V1__...sql` 부터 시작한다
- 다른 서비스의 데이터는 이벤트로 받은 사본으로 둔다. 권한은 사본으로 판단하지 않고 `/internal` 로 주인에게 묻는다

## 3. 요청

- `gateway` 의 `application.yml` 에 경로와 `Identity` 필터. 넓은 경로(`/api/rooms/**`, `/api/me/**`)보다 **앞에** 둔다. `GatewayTests` 에 경로를 더한다
- `/internal/...` 을 열면 `HttpSecurity.internalApi` 로 막고, 열쇠 없이·사용자로 부르면 거절되는지 테스트한다

## 4. 이벤트

- `events/` 에 예시와 표의 줄을 먼저 더하고 `EventExamples` 로 양쪽 테스트가 같이 쓴다
- 보내면: `eodiya.outbox: true`, 마이그레이션에 `outbox` 표와 publication(room 의 `V1` 끝부분), 토픽 Bean(보관 기간을 정한다), compose 두 곳에 `debezium-<서비스>`
- 받으면: 그룹 이름을 `infra/events/check.sh` 에 더한다. 놓치면 지울 것이 남는 이벤트는 `KafkaConfig.UNTIL_DONE`

## 5. 나머지 목록

- 루트 `compose.yaml` (gateway 의 `<이름>_URL` 과 `depends_on` 도)
- `.github/workflows/backend.yml` 의 이미지 목록
- `frontend/package.json` 의 `api:types`, 그다음 `./gradlew updateOpenApi` 와 `npm run api:types`
- `infra/observability/alloy/config.alloy` 의 수집 대상
- `docs/configuration.md`, `backend/README.md`, `AGENTS.md` 의 구성, `backend/.env.example` 의 포트

끝나면 `verify` 의 e2e 까지 돌리고 `bash infra/events/check.sh` 로 이벤트가 끝까지 가는지 본다.
