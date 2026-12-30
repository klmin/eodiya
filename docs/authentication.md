# 인증

왜 세션 쿠키인지는 [ADR 0002](adr/0002-session-cookie-auth.md). 여기는 무엇이 어디에 있는지만 적는다.

| 일 | 위치 |
|---|---|
| 로그인 여부, CSRF, 401/403 응답(Problem Details) | `common/security/SecurityConfig` |
| 로그인 세션 열기·닫기 | `common/security/LoginSession` |
| 컨트롤러에서 로그인한 회원 id 받기 | `@CurrentMemberId memberId: UUID` |
| 가입·재설정 인증 코드 (ADR 0006) | `member/adapter/out/redis` (`EmailCodePort`), 메일은 `member/adapter/out/mail` (`SendMailPort`) |
| 비밀번호 해시와 확인 | `member/adapter/out/security` (`PasswordHashPort`) |
| "방장만", "참여자만" 같은 업무 규칙 | domain, application.service (회원 id 를 일반 값으로 받는다) |

- 서비스와 도메인은 Spring Security 를 모른다 (`HexagonalArchitectureTest`)
- 참여자가 아닌 사람에게는 403 이 아니라 404 를 준다. 방이 있는지도 알려 주지 않는다
- 프론트는 `src/lib/api/client.ts` 의 `request()` 가 `XSRF-TOKEN` 쿠키 값을 헤더로 붙인다. 로그인 화면으로 보내는 일은 `src/features/auth/guards.tsx`

## 테스트

`ApiFlowTests` 처럼 `with(authentication(...))` 로 로그인한 요청을, `with(csrf())` 로 변경 요청을 만든다.
회원은 `TestMembers.signUp()` 으로 만들고, 보낸 메일은 `TestMailbox` 에서 읽는다.
