# 인증

로그인은 로그인 서버(auth-service)가 하고([ADR 0022](adr/0022-sso.md)), 그 뒤로는 이 서비스의 세션 쿠키로 안다([ADR 0002](adr/0002-session-cookie-auth.md)). 여기는 무엇이 어디에 있는지만 적는다.

| 일 | 위치 |
|---|---|
| 로그인 여부, CSRF, 401/403 응답(Problem Details) | `common/security/SecurityConfig` |
| 로그인 서버에 갈 주소, 토큰 받기, 이 서비스의 공개키 | `common/security/SsoClient`, 값은 `SsoProperties` |
| 로그인 서버에서 돌아온 사람을 회원으로 | `member/adapter/in/web/SsoLoginHandler` → `SignInUseCase` |
| 다른 서비스에서 로그아웃했다는 알림 확인 | `common/security/LogoutTokens`, 받는 곳은 `SsoController` |
| 로그인 세션 열기·닫기, 7일 뒤 끝내기 | `common/security/LoginSession` |
| 컨트롤러에서 로그인한 회원 id 받기 | `@CurrentMemberId memberId: UUID` |
| "방장만", "참여자만" 같은 업무 규칙 | domain, application.service (회원 id 를 일반 값으로 받는다) |

- 서비스와 도메인은 Spring Security 를 모른다 (`HexagonalRules`)
- 참여자가 아닌 사람에게는 403 이 아니라 404 를 준다. 방이 있는지도 알려 주지 않는다
- 프론트는 `src/lib/api/client.ts` 의 `request()` 가 `XSRF-TOKEN` 쿠키 값을 헤더로 붙인다. 로그인 화면으로 보내는 일은 `src/features/auth/guards.tsx`

## 테스트

`ApiFlowTests` 처럼 `with(authentication(...))` 로 로그인한 요청을, `with(csrf())` 로 변경 요청을 만든다.
회원은 `TestMembers.signUp()` 으로 만든다. 로그인까지 이어 보려면 `SsoBrowser` 를 쓴다. 로그인 서버는 `FakeSso` 가 흉내 낸다.
