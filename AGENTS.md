# AGENTS.md

AI 코딩 도구(Claude, Codex 등)가 이 저장소에서 작업·리뷰할 때 따르는 규칙.

## 프로젝트

**eodiya(어디야)**: 서로 동의한 사람끼리 켜고 끄는 실시간 위치 공유 방. 방은 채팅방처럼 계속 열려 있고 초대 링크로 들어온다.
위치 공유는 방마다 각자 켜고 끄며, 그 방에서 공유를 켠 사람끼리만 서로 본다. 웹(PWA)과 앱(Capacitor)이 같은 프론트 코드를 쓴다.
백엔드는 서비스 다섯 개이고 이벤트로 잇는다. 구조와 이벤트 규칙은 [ADR 0012](docs/adr/0012-service-split.md).
진행 상황과 다음 할 일은 [docs/PROGRESS.md](docs/PROGRESS.md), 설계 결정은 `docs/adr/`.

## 구성

- `backend/` - Spring Boot 4.2, Kotlin 2.4 (JDK 25), Gradle(Kotlin DSL). 서비스마다 폴더가 하나이고 공통 빌드 규칙은 `buildSrc/` ([README](backend/README.md))
  - `gateway/` - 밖에서 들어온 `/api` 를 서비스로 나눠 보낸다. 업무 규칙과 데이터를 두지 않는다
  - `common/` - API 서비스들이 같이 쓰는 기술 코드(오류 응답, 공통 Bean)와 테스트 규칙. 업무 규칙을 두지 않는다
  - `member/` - 가입, 로그인 세션, 계정. 약관 동의를 확인해 신원을 내주고 회원 이벤트를 보낸다. PostgreSQL(`member`), Redis(0번)
  - `room/` - 방, 초대, 대화, 차단. 회원의 이름은 사본(`members`)만 두고 이벤트로 맞춘다. PostgreSQL(`room`), jOOQ, Redis(2번, 횟수 제한)
  - `push/` - 기기의 알림 구독과 보내기. 자기 데이터베이스(`push`)를 쓴다
  - `location/` - 위치 공유, 실시간 연결, 도착, 중간 지점과 주변. 표가 없고 Redis(1번)만 쓴다
- `docs/kotlin-vs-java.md` - 자바 버전과 다른 점. 코틀린 관련 판단이 필요하면 먼저 본다
- `openapi/<서비스>.json` - API 계약. 백엔드 `./gradlew updateOpenApi`로 생성, 프론트 `npm run api:types`로 타입 생성
- `events/` - 서비스끼리 Kafka 로 주고받는 이벤트의 형식과 예시 ([README](events/README.md)). 이벤트를 더하거나 바꾸면 여기부터 고친다
- `infra/events/` - outbox 를 읽어 Kafka 로 보내는 Debezium 설정
- `docs/configuration.md` - 설정값 목록. 환경변수를 추가하거나 바꾸면 이 문서와 해당 `.env.example`도 같이 고친다
- `docs/authentication.md` - 인증 코드를 무엇을 어디에 두는지
- `.claude/`, `.githooks/` - 작업 하네스: 훅(머지된 마이그레이션 수정·attribution 차단, 프론트 lint), 스킬, 서브에이전트 `privacy-reviewer`, push 전 빠른 검사(`git config core.hooksPath .githooks`)
- `infra/aws/`, `infra/prod/` - 운영 서버를 만드는 CloudFormation 과 거기서 도는 compose. 서비스의 환경변수를 더하면 루트 `compose.yaml` 과 `infra/prod/compose.yaml` 을 같이 고친다 ([README](infra/aws/README.md))
- `infra/observability/` - 로컬 모니터링 스택 ([README](infra/observability/README.md))
- `frontend/` - React 19 + Vite (SPA, CSR), React Router, TanStack Query, TypeScript, Tailwind 4, shadcn/ui ([README](frontend/README.md))

## 명령

```bash
# backend (JDK 25)
cd backend && ./gradlew build   # 포맷 검사(ktlint) 포함. 포맷 고치기: ./gradlew spotlessApply

# frontend (Node 22.22.2+, 24.15+ 또는 26+. CI와 Docker 이미지는 26 LTS)
cd frontend && npm ci
npm run format:check && npm run lint && npm run typecheck && npm test && npm run build
```

작업을 끝내기 전에 바뀐 쪽의 명령을 돌려서 통과시킨다.
백엔드 빌드는 jOOQ 코드 생성(`generateJooq`)에 Docker가 필요하다. 처음 빌드할 때, 마이그레이션을 바꾼 뒤, `clean` 뒤에는 Docker 없이 빌드할 수 없다.
코드가 이미 생성돼 있으면 Docker 없이도 빌드되고, Testcontainers 테스트만 skip되어 CI에서만 돈다.

## 위치 데이터 규칙

- 위치는 **현재 값만** 둔다. 이동 경로·이력을 저장하지 않는다. PostgreSQL 에 위치를 넣지 않는다
- 저장한 위치에는 항상 만료 시간이 있고, 공유를 끄거나 방을 나가거나 방이 없어지면 바로 지운다
- **상호 동의**: 위치는 그 방의 참여자이면서 그 방에서 지금 공유를 켠 사람끼리만 보낸다. 끈 사람에게는 남의 위치도 가지 않는다. 서버가 매번 확인하고, 화면에서 숨기는 것에 기대지 않는다
- 어느 한쪽이라도 차단했으면 같은 방에서 둘 다 공유를 켜도 서로 보이지 않는다 (ADR 0013)
- 도착 알림의 목적지도 위치다. 정한 사람에게만 보이고, 그 방의 공유가 꺼지면 바로 지운다. 방에는 도착했다는 말만 남긴다. 남은 거리와 시간도 목적지를 드러내므로 본인 화면에서만 계산하고, 누를 때만 도착할 시각을 알린다 (ADR 0016)
- 좌표를 로그·예외 메시지·메트릭·트레이스에 남기지 않는다
- 앱은 공유를 켠 동안에만 백그라운드 위치를 읽는다. 플러그인 로그에 좌표가 찍히지 않게 `loggingBehavior: "none"` 을 유지한다 (ADR 0010)
- 약속은 장소 이름만 두고 좌표는 두지 않는다. 시간이 되어도 공유를 켜지 않고 묻기만 한다. 끝난 약속은 지우고, 되풀이하는 것은 다음 것으로 넘긴다 (ADR 0015, 0029)
- 공유는 기본이 꺼짐이고, 켤 때 기간(1시간 / 오늘까지 / 끌 때까지)을 고른다. 켠 것을 잊지 않게 공유 중임을 화면에 항상 보여 준다

## 서비스 분리 규칙 (ADR 0012)

- 새 기능은 나중에 떼어낼 수 있게 만든다. 다른 기능의 표를 조인하거나 외래 키로 가리키지 않는다
- 다른 서비스의 데이터를 보여 줘야 하면 이벤트로 받은 사본을 둔다(room 의 `members`). 권한은 사본으로 판단하지 않고 주인에게 묻는다
- 다른 기능에 일어난 일을 알릴 때는 직접 부르지 않고 이벤트를 내보낸다. 지금 답이 필요한 확인만 `port.in` 으로 부른다
- 다른 서비스가 될 기능으로 가는 이벤트는 `Outbox.append`(데이터를 바꾸는 트랜잭션 안) → Kafka 로 보내고 `adapter/in/kafka` 에서 받는다. 토픽은 보내는 쪽이 보관 기간을 정해 만든다
- 서비스는 다른 서비스의 코드에 의존하지 않는다. `common` 만 같이 쓴다. 어기면 빌드가 실패한다(`eodiya.service.gradle.kts`)
- 받는 쪽은 보내는 쪽의 클래스를 쓰지 않고 필요한 필드만 읽는다. 양쪽 테스트가 `events/` 의 같은 예시를 쓴다
- 좌표는 이벤트에 싣지 않는다
- 떼어낸 서비스는 세션을 모른다. gateway 의 `Identity` 필터가 넣은 신원(JWT)만 믿는다. 새 경로를 열 때 이 필터를 빠뜨리지 않는다
- 사용자의 요청 없이 다른 서비스를 부르는 곳은 `/internal/...` 로 열고 `InternalApiKey` 로 확인한다. gateway 에 경로를 열지 않는다
- 공유는 "한 번의 참여"(`joinedAt`)에 묶는다. 나감 이벤트가 늦거나 두 번 와도 예전 공유가 살아나지 않는다
- 로그인에 딸린 것을 두는 서비스는 `login-ended` 이벤트로 지운다. 세션을 닫는 곳은 `LoginSession` 하나다
- 탈퇴는 되돌아가지 않는다. 사본의 탈퇴 표시를 지우거나 이름을 되살리지 않는다
- 놓치면 지워야 할 것이 남는 이벤트는 `KafkaConfig.UNTIL_DONE` 으로 받아 될 때까지 다시 한다

## 채팅 규칙

- 메시지는 그 방의 참여자에게만, 들어온 뒤의 것(`seq > joined_seq`)만 보낸다. 서버가 조회할 때마다 확인한다
- 차단한 사람의 메시지는 내용을 비워 보내고 알림을 보내지 않는다. 자리는 남겨 번호가 이어지게 한다
- 지운 메시지는 내용을 비우고 자리(`seq`)를 남긴다. 지울 때 방의 `deleted_message_count` 를 같이 올려야 열린 화면이 알아챈다 (ADR 0014)
- 사진은 `Photo.clean` 으로 다시 그린 것만 저장한다. 받은 파일을 그대로 두면 찍은 곳(EXIF)이 남는다. 볼 때마다 메시지와 같은 권한을 확인하고, S3 의 주소를 밖에 내주지 않는다 (ADR 0017)
- 사진이 딸린 행을 지울 때는 같은 트랜잭션에서 `photo_trash` 에 적는다. S3 는 스케줄러만 지운다
- 찾을 때도 읽을 때와 같은 것만 본다. 지웠거나 차단한 사람의 메시지는 찾은 수에도 넣지 않는다. 찾는 말은 접속 기록에 남지 않게 주소가 아니라 본문으로 받는다
- 공지는 번호만 저장하고 내용은 `ReadMessagesUseCase.find` 로 읽는다. 대화에서 볼 수 없는 것은 공지로도 보이지 않는다 (ADR 0025)
- 반응은 내용을 볼 수 있는 메시지에만 하고, 차단한 사람의 것은 빼고 보여 준다. 바꿀 때 방의 `reaction_change_count` 를 같이 올려야 열린 화면이 알아챈다. 알림은 보내지 않는다 (ADR 0026)
- 메시지 글은 보낸 사람만 15분 안에 고치고, 고치기 전의 글은 어디에도 남기지 않는다. 반응처럼 `reaction_change_count` 를 올리고 알림은 다시 보내지 않는다 (ADR 0031)
- 방 목록의 마지막 메시지도 대화와 같은 규칙으로 가린다. chat 이 `ChatService.shownTo` 로 만들고 room 은 메시지 내용을 모른다 (ADR 0027)
- 부른 사람(`@닉네임`)은 저장할 때 서버가 글에서 찾는다. 방 알림을 끈 사람에게도 가고, 보낸 사람을 차단한 사람에게는 가지 않는다. 가지 않는 것을 보낸 사람에게 알리지 않는다 (ADR 0028)
- 신고에는 신고한 때의 글과 사진을 서버가 읽어 담는다. 볼 수 있는 메시지만 신고할 수 있고, 운영자가 처리를 마치거나 메일로 보낸 지 30일이 지나면 지운다. 상대에게 알리지 않는다 (ADR 0032, 0047)
- 밖의 스크립트(광고 측정, 분석)를 앱(`index.html`)에 넣지 않는다. 넣는다면 `about.html` 에만 (ADR 0049)
- `/api/operator` 아래는 운영자만 부른다. 운영자는 `OPERATOR_ACCOUNTS` 로만 정한다. 신고된 것 말고 대화나 위치를 보는 API 를 만들지 않는다 (ADR 0047)
- 메시지 내용을 로그·예외 메시지·WebSocket 신호에 싣지 않는다. 푸시 알림에는 받는 브라우저만 풀 수 있게 암호화해서 싣는다
- 안 읽은 수는 메시지를 세지 않고 `last_message_seq - greatest(joined_seq, read_seq)` 로 구한다
- 보내는 화면은 보낼 때마다 `requestId` 를 만들고, 다시 보낼 때만 같은 것을 쓴다. 이미 남은 것인지는 방 행을 잠근 뒤에 본다 (ADR 0024)
- `seq` 는 방 행을 잠근 뒤에만 매긴다. 잠그지 않으면 이어 읽는 쪽이 메시지를 건너뛴다

## 백엔드 구조 (기능별 패키지 + 헥사고날)

서비스(`backend/<서비스>/`) 안의 구조다. 패키지 루트는 `com.klmin.eodiya`. 기능마다 패키지를 만들고 그 안을 아래처럼 나눈다.

```
<feature>/domain/                    도메인 모델, 규칙. Spring/JPA/Validation/Jackson/Swagger 의존 금지
<feature>/application/port/in/       유스케이스 인터페이스 (+ Command/Query data class)
<feature>/application/port/out/      외부 의존 포트 인터페이스
<feature>/application/service/       유스케이스 구현. @Transactional은 여기
<feature>/application/               기능 예외 (예: RoomNotFoundException)
<feature>/adapter/in/web/            컨트롤러, Request/Response DTO
<feature>/adapter/in/kafka/          다른 서비스의 이벤트 받기
<feature>/adapter/in/schedule/       때가 되면 유스케이스 부르기 (서버가 여럿이어도 한 번만 되게)
<feature>/adapter/out/event/         이벤트 보내기 (outbox)
<feature>/adapter/out/persistence/   JPA 엔티티/리포지토리, jOOQ 조회, 포트 구현
common/error/                        공통 예외 (DomainValidationException, NotFoundException)
common/web/                          전역 예외 처리 (Problem Details)
common/config/                       공통 Bean
common/outbox/                       이벤트를 데이터와 같은 트랜잭션에 남기기
common/jooq/                         jOOQ 생성 코드 (빌드 시 생성, 커밋 X)
```

`HexagonalRules`(`common` 의 testFixtures)를 서비스마다 `ArchitectureTest` 가 검사한다:

- 기능 안에서는 `adapter -> application -> domain` 방향만
- 컨트롤러(adapter.in)는 `port.in`만 사용. 서비스나 `port.out`을 직접 쓰지 않는다
- adapter.in과 adapter.out은 서로 참조하지 않는다
- `port.out`과 adapter.out은 `port.in`(Command/Query/Result)을 쓰지 않는다. 출력 포트는 전용 타입을 쓴다
- 다른 기능은 그 기능의 `application.port.in`과 `domain`으로만 접근. 기능 간 순환 참조 금지
- `common`은 특정 기능을 참조하지 않는다
- jOOQ(`org.jooq`, `common.jooq`)는 adapter.out에서만 사용
- Spring Security는 application, domain에서 사용 금지. 인증 정보는 adapter.in에서 꺼내 Command에 사용자 id로 넘긴다
- adapter.out의 최상위 클래스(JPA 엔티티, 리포지토리, 어댑터)는 `internal`(또는 `private`). 엔티티를 어댑터 밖으로 내보내지 않고 도메인 모델로 변환한다
- `@Transactional`(클래스, 메서드)은 `application.service`에만
- 현재 시각은 `Clock` Bean 주입. `Instant.now()`, `LocalDateTime.now()`, `YearMonth.now()` 같은 java.time 타입의 직접 호출, 코틀린 `Clock.System.now()`, `System.currentTimeMillis()` 금지(`now(clock)`, `clock.millis()`는 허용), `Clock.systemUTC()` 등은 `common.config`에서만

그 외:

- 수정은 서비스에서 조회 -> 도메인 메서드로 변경 -> `Update...Port`로 넘기고, 어댑터가 영속 엔티티에 값을 옮겨 더티 체킹으로 반영한다 (`RoomPersistenceAdapter.update` 참고)
- 도메인 규칙 위반은 `DomainValidationException`(400), 없는 리소스는 `NotFoundException`을 상속한 기능 예외(404)
- 목록 API는 커서 페이징이 기본이다 (`ListMyRoomsQuery` 참고. id 가 UUIDv7 이라 id 를 그대로 커서로 쓴다). 전체 목록을 한 번에 돌려주는 API를 만들지 않는다
- 저장/수정은 JPA, 검색/통계 같은 조회는 jOOQ. jOOQ 코드는 Flyway 마이그레이션으로 빌드 때 생성되니 직접 고치지 않는다
- id 는 앱이 저장 전에 만든다(`common.id.newId()`, UUIDv7)
- 로그인한 회원 id 는 컨트롤러에서 `@CurrentMemberId` 로만 받는다(어느 기기의 로그인인지도 필요하면 `Identity`). 경로·본문·헤더로 받지 않는다
- 누가 위치를 볼 수 있는지는 `LiveRoom.viewedBy` 한 곳에서만 정한다. HTTP 와 WebSocket 응답 모두 이것을 거친다 (ADR 0003)
- 동시에 바뀔 수 있는 방은 `findBy...ForUpdate` 로 잠그고 읽은 뒤 바꾼다
- 스키마 변경은 Flyway `V{n}__설명.sql`로만. 머지된 마이그레이션은 고치지 않는다
- 로그는 SLF4J로 남긴다. traceId는 자동으로 붙으니 직접 넣지 않는다. 개인정보, 비밀값은 로그에 남기지 않는다

### 코틀린 (자세한 이유는 docs/kotlin-vs-java.md)

- `in`은 예약어라 `port.`in``, `adapter.`in`` 처럼 백틱으로 쓴다
- Command/Query/Result/Request/Response는 `data class`. 도메인 모델과 JPA 엔티티는 일반 class (data class의 `copy`, equals 문제)
- 생성 시 검증은 `init { }`. 상수는 `companion object`의 `const val`
- 요청 DTO의 필수 값도 `String?` + `@field:NotBlank`로 받는다 (빠진 값을 Bean Validation 오류로 응답하려고). 검증 어노테이션은 `@field:`를 붙인다
- "없을 수 있음"은 `Optional` 대신 nullable 타입(`Room?`). Spring Data는 `findByIdOrNull`
- `!!`는 검증을 통과했거나 저장된 값처럼 null이 아님이 확실한 곳에서만 쓴다
- 응답의 nullable 필드는 `@field:Schema(types = ["string", "null"])`처럼 직접 적는다 (springdoc 의 코틀린 nullable 자동 표시를 꺼 둠)

### 테스트

- domain: 순수 단위 테스트
- application.service: `port.out`을 인메모리 구현으로 바꿔서 단위 테스트
- adapter.in.web: `@WebMvcTest` + `@MockkBean`(springmockk)으로 유스케이스 mock. MockMvc 코틀린 DSL(`mockMvc.post(...) { }.andExpect { }`)
- adapter.out.persistence: JPA는 `@DataJpaTest`, jOOQ는 `@JooqTest`. 둘 다 Testcontainers PostgreSQL + `@Testcontainers(disabledWithoutDocker = true)`

## 프론트엔드

- React + Vite SPA(CSR)다. `vite build`가 정적 파일(`dist/`)을 만들고, 운영에서는 nginx(`frontend/nginx/`)가 서빙하면서 `/api`를 백엔드로 넘긴다. 개발 서버는 `vite.config.ts`의 `server.proxy`가 같은 일을 한다
- 화면 경로는 React Router(`src/app.tsx`의 `<Routes>`). 화면은 `src/pages/`, 기능별 컴포넌트와 폼 처리는 `src/features/<기능>/`
- 백엔드 호출은 같은 오리진의 `/api/...`로만. `src/lib/api/client.ts`의 `request()`를 쓰고 기능별 파일(`rooms.ts` 등)에 함수를 둔다. 백엔드 주소를 브라우저 코드에 넣지 않는다
- 조회는 TanStack Query `useQuery`, 키는 기능별로 모아 둔다(`roomKeys`). URL에서 받은 id, 커서는 검증한 뒤 쓴다(`isRoomId`, `isInviteCode`)
- 변경은 `features/<기능>/actions.ts`의 함수 + `useActionState`. 성공하면 `queryClient.invalidateQueries`로 다시 불러온다. 예상 가능한 오류는 throw 말고 상태로 반환
- 브라우저 코드에서 읽는 환경변수는 `VITE_` 접두사가 필요하고 빌드에 그대로 들어간다. 비밀값은 넣지 않는다
- UI는 `src/components/ui/`의 shadcn/ui 컴포넌트를 쓴다. 추가는 `npx shadcn@latest add <이름>`. 색은 테마 토큰(`text-muted-foreground` 등)
- 린트는 `npm run lint`(ESLint), 포맷은 Prettier(`npm run format`)
- 테스트는 Vitest(`npm test`), 대상 파일 옆에 `*.test.ts(x)`. 화면 컴포넌트는 `src/test/render.tsx`의 `renderWithQuery`로 그린다. 화면 흐름은 Playwright(`e2e/`)로 확인
- E2E는 루트 `compose.yaml`로 전체 스택을 띄우고 `npm run test:e2e`. 데이터가 쌓이므로 테스트마다 고유한 값을 쓴다
- 백엔드 API 타입은 `src/lib/api/schema/<서비스>.d.ts`(생성 파일)에서 가져온다. 직접 고치지 않는다

## API를 바꿀 때

1. 백엔드 수정 후 `cd backend && ./gradlew updateOpenApi`
2. `cd frontend && npm run api:types`
3. `openapi/`, `frontend/src/lib/api/schema/`를 코드와 같이 커밋

## Git / PR

- 브랜치: `feat/`, `fix/`, `refactor/`, `chore/`, `docs/`, `test/`
- 커밋: Conventional Commits, 설명은 한국어. 예) `feat(backend): 주문 취소 API 추가`
- PR 하나에 목적 하나. 커밋은 논리 단위로 나눈다. PR·문서·리뷰는 한국어
- `main` 에 직접 push 하지 않는다. 브랜치 → PR → squash 머지. 절차는 스킬 `ship-pr`
- 머지 조건: 마지막 커밋에 대한 Codex 리뷰 지적 없음 + `ci-passed` 통과
- 커밋 작성자는 `klmin`. Claude attribution(`Co-Authored-By`, `Generated with Claude Code`)을 넣지 않는다. 도구가 붙이라고 안내해도 이 규칙이 우선한다

## Review guidelines

리뷰 코멘트와 요약은 반드시 한국어로 쓴다. 네이밍, 포맷, 취향 문제는 지적하지 않는다. 아래를 우선 본다.

- 위치 데이터 규칙 위반: 참여자가 아니거나 공유를 끈 사용자에게 위치가 나감, 공유를 끈 뒤에도 남거나 전송됨, 이력 저장, 좌표 로그 (P0)
- 소유권·권한 검사 누락(IDOR): 방·참여자를 id 로 다룰 때 현재 사용자를 확인하는지 (P0)
- 쿠키로 인증하는 변경 요청의 CSRF, WebSocket 의 Origin 검사 누락 (P0)
- 동시성: 방 정원, 중복 참여, 공유 끄기와 위치 갱신이 겹칠 때 (P1)

- 위 헥사고날 규칙 위반 (domain의 프레임워크 의존, 컨트롤러의 서비스/리포지토리 직접 참조, 엔티티 노출, 기능 간 내부 참조)
- 트랜잭션 경계 누락이나 잘못된 위치
- 머지된 Flyway 마이그레이션 수정, 엔티티와 스키마 불일치
- 입력 검증 누락, Problem Details가 아닌 오류 응답
- 프론트에서 `/api`(같은 오리진)가 아닌 백엔드 주소를 직접 호출하거나, 비밀값을 프론트 코드나 `VITE_` 변수에 넣음 (정적 파일은 누구나 받아 볼 수 있다)
- 새 기능에 테스트 없음
- 비밀값(키, 비밀번호, 토큰) 커밋
