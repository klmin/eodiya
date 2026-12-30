---
name: ship-pr
description: 이 저장소에서 작업을 PR 로 올리고 머지까지 가져가는 절차. 브랜치·커밋·검증·PR 본문·Codex/CI 확인·머지 조건. 커밋하거나 PR 을 열거나 머지할 때 쓴다.
---

# PR 올리기·머지

규칙의 원본은 [AGENTS.md](../../../AGENTS.md) "Git / PR" 이다. 여기는 순서만 적는다.

## 1. 브랜치·커밋

- main 에서 `feat/`·`fix/`·`refactor/`·`chore/`·`docs/`·`test/`·`ci/` 브랜치. PR 하나에 목적 하나
- 커밋 작성자 `klmin`, Conventional Commits, 설명은 한국어
- Claude attribution 은 넣지 않는다 (훅 `guard-attribution.sh` 가 막는다)

## 2. 검증

`verify` 스킬대로 바뀐 쪽을 돌린다. `.github/workflows` 를 바꿨으면 `actionlint`, 셸 스크립트는 `shellcheck`.
위치·방 권한·실시간 전송·인증에 닿으면 push 전에 서브에이전트 `privacy-reviewer` 로 한 번 본다.

## 3. PR

- 본문은 `.github/PULL_REQUEST_TEMPLATE.md` 의 `## Summary`(왜, 1~2줄)·`## Notes`(확인 방법, 범위 밖·남은 일)
- draft 로 열었으면 ready 로 바꿔야 Codex 가 리뷰한다

## 4. 머지 조건 (둘 다)

1. CI: 집계 체크 `ci-passed` 통과
2. Codex: **마지막 커밋**에 대한 `chatgpt-codex-connector[bot]` 결과가 지적 없음 (리뷰의 `commit_id` 가 head sha 와 같은지 본다). 요약 댓글이 "지적 없음"이어도 인라인 댓글(`pulls/{n}/comments`)이 있을 수 있으니 **둘 다** 본다. 지적이 오면 고쳐서 push 하고 다시 받는다. `CODEX_TRIGGER_PAT` 이 없으면 PR 에 직접 `@codex review` 댓글을 단다

그 뒤 squash 머지. head sha 를 고정한다: `gh api -X PUT repos/klmin/eodiya/pulls/<번호>/merge -f merge_method=squash -f sha=<head sha>`

## 5. 머지 후

다음 PR 에서 [docs/PROGRESS.md](../../../docs/PROGRESS.md) 를 갱신한다.
