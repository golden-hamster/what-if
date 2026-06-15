---
name: pull-request
description: 구현과 commit 이후 GitHub Pull Request를 준비하거나 생성/수정한다. PR 제목/본문 작성, issue 연결, branch push, gh pr create/edit, label 적용, draft 또는 ready PR 생성 요청을 받았을 때 사용한다.
---

# Pull Request

## 절차
1. 현재 branch, `git status --short`, base/head branch, PR에 포함될 commit 범위를 확인한다.
2. 변경 영역의 검증 결과와 사용자가 요청한 PR 성격을 확인한다.
3. `.agents/templates/PR.md`를 참고해 PR body를 작성하되, 내용 없는 섹션은 제거한다.
4. branch가 remote에 없으면 push한다.
5. PR 생성은 `gh pr create`, 기존 PR 수정은 `gh pr edit`을 사용한다.
6. 필요한 label을 적용한다.
7. PR URL, base/head branch, draft 여부, 적용 label을 보고한다.

## 제목
- 기본 형식은 `<type>: 한국어 요약`을 사용한다.
- `type`은 변경 성격에 맞춘다.
- 제목만 보고 변경 목적을 알 수 있게 작성한다.

예시:

```text
feat: 턴 기반 거래 화면 연동
```

## Body 작성 기준
- 기본 언어는 한국어다.
- PR을 처음 읽는 사람이 이전 흐름, 변경 이유, 변경 후 흐름을 이해할 수 있게 쓴다.
- 설계 판단이 들어간 작업은 `Problem`, `Analyze`, `Action` 관점으로 정리한다.
- 단순 문서 수정, 설정 정리, 스타일 수정처럼 별도 설계 설명이 필요 없는 PR은 필요한 항목만 남긴다.
- `Problem`에는 왜 이 문제가 중요한지 적는다.
- `Analyze`에는 선택지별로 장점과 단점을 바로 아래에 묶고, 마지막에 선택 기준을 적는다.
- `Action`에는 선택한 방식, 선택한 이유, 얻은 이득, 감수한 비용, 변경한 구조 또는 동작 순서로 적는다.
- public API, DB schema, 인증/권한 변경이 있으면 영향 범위를 명확히 적는다.
- `Closes #<issue-number>`는 참고 섹션에 둔다.

## Mermaid 기준
- 구조, 흐름, 상태 전이, 책임 분리가 글만으로 길어질 때만 Mermaid를 넣는다.
- Mermaid 코드펜스는 반드시 여는 줄과 닫는 줄을 분리한다.
- 한 줄짜리 단일 백틱 fence를 사용하지 않는다.
- 노드 label은 따옴표로 감싸고, 노드 id는 영문/숫자 중심으로 둔다.

올바른 예시:

````markdown
```mermaid
flowchart TB
    Select["진행 단위 선택"] --> Advance["진행 요청"]
    Advance --> Refresh["화면 갱신"]
```
````

## Body 전달 방식
- PR body는 UTF-8 Markdown 파일로 작성하고 `--body-file <path>`로 전달한다.
- 긴 본문을 shell 인라인 문자열이나 escape가 필요한 문자열로 직접 전달하지 않는다.
- API path와 함수명은 백틱으로 감싸고, 불필요한 역슬래시를 붙이지 않는다.
- `gh pr create` 또는 `gh pr edit` 후 `gh pr view --json body --jq .body`로 본문을 확인한다.
- 본문에 Unicode replacement character(`U+FFFD`), ASCII 제어문자, 단일 백틱 Mermaid fence가 보이면 즉시 수정한다.

## Label 기준
사용 가능한 label은 `BE`, `FE`, `FEAT`, `REFACTOR`, `BUG`, `CHORE`, `DOCS`, `PERF`, `FIX`이며 여러 개를 함께 사용할 수 있다.

- 백엔드 변경: `BE`
- 프론트엔드 변경: `FE`
- 새 기능 구현: `FEAT`
- 리팩터링: `REFACTOR`
- 버그 또는 장애 해결 작업: `FIX`
- 설정, 정리, 의존성, 빌드 등 기능 외 변경: `CHORE`
- 문서 변경: `DOCS`
- 성능 개선: `PERF`

## Draft / Ready 기준
- 검증이 끝났고 사용자가 ready PR을 요청하면 ready PR로 만든다.
- 검증이 일부 남았거나 사용자가 초안을 요청하면 draft PR로 만든다.
