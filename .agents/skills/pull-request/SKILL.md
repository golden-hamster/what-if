---
name: pull-request
description: 구현과 commit 이후 GitHub Pull Request를 준비하거나 생성한다. Codex가 PR 제목/본문 작성, issue 연결, branch push, gh pr create 실행, label 적용, draft 또는 ready PR 생성을 요청받았을 때 사용한다.
---

# Pull Request 준비

## 목적
현재 branch의 commit을 리뷰 가능한 Pull Request로 정리하고, 필요한 경우 GitHub CLI로 PR을 생성하거나 갱신한다.

## 절차
1. 현재 branch를 확인한다: `git branch --show-current`.
2. 변경 상태를 확인한다: `git status --short`.
3. base branch와 remote를 확인한다.
4. PR에 포함될 commit을 확인한다.
5. 필요한 검증이 완료되었는지 확인한다.
6. `/.agents/templates/PR.md` 구조를 기준으로 PR body를 작성한다.
7. branch가 remote에 없으면 push한다.
8. 사용자가 PR 생성을 요청하면 `gh pr create`를 사용한다.
9. label 기준에 맞춰 PR label을 적용한다.
10. 생성된 PR URL, draft 여부, base/head branch, label을 보고한다.

## PR 제목
- 기본 형식은 `<type>: 한국어 요약`을 사용한다.
- `type`은 branch type, issue 성격, 실제 변경 성격에 맞춘다.
- 제목은 리뷰어가 변경 목적을 바로 알 수 있게 작성한다.

예:

```text
refactor: 시뮬레이션 tick 처리 파이프라인 분리
```

## PR 본문 품질 기준
PR 본문은 리뷰어가 이전 대화나 작업 로그를 몰라도 이해할 수 있어야 한다.

설계 판단이 있는 PR은 Problem, Analyze, Action 관점으로 작성한다. 단순 문서 수정, 설정 정리, 오타 수정처럼 별도 판단이 없는 PR은 별도 설계 판단 섹션을 만들지 않고 필요한 요약만 남긴다.

- Problem: 왜 이 문제가 중요한가
- Analyze: 어떤 선택지를 검토했고 각 선택지의 장점과 단점이 무엇인가
- Action: 어떤 방식을 선택했고 왜 선택했으며 무엇을 얻고 감수했는가

- 왜 변경했는지
- 기존 구조 또는 기존 동작이 무엇이었는지
- 기존 구조의 문제가 무엇이었는지
- 변경 후 구조 또는 새 흐름이 무엇인지
- 중요한 설계 선택, 얻은 이득, 감수한 비용
- API, 인증/권한, DB, 프론트엔드, 백엔드 영향 범위
- 남은 위험, 후속 작업, 리뷰 포인트

## 다이어그램 기준
구조, 흐름, 책임 분리, 상태 전이, 비동기 처리, SSE, 동시성, 데이터 흐름이 포함된 PR은 Mermaid 다이어그램을 사용한다.

권장 다이어그램:

- 기존 구조: 변경 전 책임이 어디에 몰려 있었는지 보여준다.
- 변경 후 구조: 새 책임 경계와 호출 방향을 보여준다.
- 처리 순서: sequence diagram으로 service 간 호출 흐름을 보여준다.
- 상태/분기: flowchart로 성공/실패, checkpoint, 상태 전이를 보여준다.

작은 문서 수정이나 단순 설정 변경처럼 구조 이해가 필요 없는 PR은 다이어그램을 생략할 수 있다.

## PR Body 작성 방식
- 기본 언어는 한국어다.
- 빈 placeholder 섹션은 남기지 않는다.
- public API, DB schema, 인증/권한 변경이 있으면 영향 범위에 명확히 적는다.
- PR body에 긴 한글 본문이나 Mermaid가 있으면 실제 UTF-8 no BOM 파일을 만들고 `--body-file <path>`로 전달한다.
  - PowerShell inline string, pipe, `--body-file -`는 사용하지 않는다.
  - Windows PowerShell에서는 .NET `UTF8Encoding(false)`로 임시 body 파일을 만든다.
  - PR 생성 또는 갱신 후 임시 body 파일은 삭제한다.

## 참고 섹션
- 남은 위험:
- 후속 작업:
- 리뷰 포인트:
- 완료 이슈: `Closes #<issue-number>`
- 관련 이슈: `Refs #<issue-number>`

## Label 기준
사용 가능한 label은 `BE`, `FE`, `FEAT`, `REFACTOR`, `BUG`, `CHORE`, `DOCS`, `PERF`, `FIX`다. 여러 개를 함께 사용할 수 있다.

- 백엔드 변경: `BE`
- 프론트엔드 변경: `FE`
- 새 기능 구현: `FEAT`
- 리팩터링: `REFACTOR`
- 버그 또는 장애 해결 작업: `FIX`
- 설정, 정리, 의존성, 빌드 등 기능 외 변경: `CHORE`
- 문서 변경: `DOCS`
- 성능 개선: `PERF`

## Draft / Ready 기준
- 검증이 완료되고 사용자가 ready PR을 요청하면 ready PR로 만든다.
- 검증이 일부 남았거나 사용자가 초안 요청을 하면 draft PR로 만든다.
