@AGENTS.md

## 스킬

- `add-backend-usecase` - 백엔드 기능 추가
- `add-service` - 새 백엔드 서비스 추가
- `add-frontend-feature` - 백엔드 API를 쓰는 화면 추가
- `verify` - 백엔드, 프론트 전체 검증
- `ship-pr` - 커밋, PR, 머지 절차
- `new-adr` - 설계 결정 기록

서브에이전트 `privacy-reviewer` - push 전에 위치 프라이버시·권한만 리뷰

프론트 `.ts`/`.tsx` 파일을 수정하면 hook이 그 파일에 `prettier --write`, `eslint --fix`를 돌린다.
