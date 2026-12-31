# eodiya (어디야)

서로 동의한 사람끼리 켜고 끄는 실시간 위치 공유 방. 약속, 저녁 귀가, 가족, 여행 어디에나 쓴다.

- 방은 채팅방처럼 계속 열려 있고, 위치 공유는 **방마다 각자** 켜고 끈다. 기본은 꺼짐이다
- 방에 들어온 것만으로는 위치가 보이지 않는다. **그 방에서 공유를 켠 사람끼리만** 서로 본다
- 방마다 채팅이 있고, 들어온 뒤의 대화만 보인다 ([ADR 0004](docs/adr/0004-chat-by-sequence.md))
- 위치는 현재 값만 만료 시간을 두고 보관한다. 이동 이력을 남기지 않는다 ([ADR 0001](docs/adr/0001-location-is-ephemeral.md))
- 진행 상황은 [docs/PROGRESS.md](docs/PROGRESS.md)

## 구성

- `backend/` - 서비스마다 폴더 하나(`gateway`, `member`, `room`, `push`, `location`). Spring Boot 4.2, Kotlin 2.4 (JDK 25), 헥사고날, PostgreSQL, Flyway, JPA + jOOQ, Redis(세션, 현재 위치), WebSocket, Kafka + Debezium(이벤트)
- `frontend/` - React 19 + Vite SPA, TanStack Query, TypeScript, Tailwind 4, MapLibre. nginx가 정적 파일을 서빙하고 `/api`를 백엔드로 넘긴다
- `compose.yaml` - 전체 스택을 이미지로 실행 (E2E, 로컬 확인)
- `openapi/` - API 스펙 (백엔드에서 생성, 프론트 타입 생성에 사용)
- `infra/observability/` - 모니터링 스택 (Prometheus, Loki, Tempo, Grafana, Alloy)
- `infra/aws/`, `infra/prod/` - 운영 배포 ([따라 하기](infra/aws/README.md))
- `docs/` - 진행 상황, ADR, [설정값](docs/configuration.md)

## 필요한 것

- JDK 25
- Node.js 22.22.2+, 24.15+ 또는 26+ (CI와 Docker 이미지는 26 LTS. 25는 Vitest가 지원하지 않음)
- Docker

## 실행

로컬 실행에 넣어야 하는 설정값은 없다. 바꿀 수 있는 값과 운영에서 넣을 값은 [docs/configuration.md](docs/configuration.md).
IntelliJ에서는 `.run/`의 실행 설정(backend bootRun, frontend dev 등)을 바로 쓸 수 있다.

```bash
# 백엔드 (compose.yaml의 PostgreSQL, Redis, Kafka 등이 같이 뜸)
cd backend
./gradlew bootRun --parallel

# 프론트엔드
cd frontend
cp .env.example .env.local
npm ci
npm run dev
```

http://localhost:3000

전체를 이미지로 띄울 때:

```bash
(cd backend && ./gradlew bootJar)
docker compose up -d --build --wait
```

모니터링은 [infra/observability](infra/observability/README.md) 참고.

## CI

PR은 `ci` 워크플로가 바뀐 경로에 맞는 검사를 부르고 `ci-passed`로 결과를 모은다.
push마다 Codex 리뷰를 다시 요청하려면 Actions secret `CODEX_TRIGGER_PAT`(이 저장소만, Pull requests·Issues Read and write)을 등록한다.

작업 규칙은 [AGENTS.md](AGENTS.md) 참고.

## License

[MIT](LICENSE)
