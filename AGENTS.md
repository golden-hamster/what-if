# AGENTS.md

## 적용 범위
이 문서는 프로젝트 루트와 전체 구조 판단에 적용한다.

이 저장소는 루트 아래에 `front/`와 `back/`을 분리해 둔 구조다.

## 작업 라우팅
- 백엔드 작업은 `back/AGENTS.md`를 읽고 그 지침을 따른다.
- Gradle 빌드는 루트가 아니라 `back/`에 있으므로 백엔드 명령은 `back/` 기준으로 실행한다.
- 프론트엔드 작업은 `front/AGENTS.md`를 읽고 그 지침을 따른다.
- 루트 공통 설정, repository 구조, gitignore, 공통 Agent 문서 구조를 바꾸는 작업은 이 문서와 관련 하위 `AGENTS.md`를 함께 확인한다.

## Agent 작업 지침
- 전체 프로젝트 공통 Agent 지침은 `/.agents/` 아래에 둔다.
- issue 생성, issue 시작, branch, commit, PR 같은 공통 workflow는 `/.agents/skills/`를 따른다.
- branch 이름은 `branch` skill의 `<type>/#<issue-number>-<short-slug>` 형식을 따른다.
- 작업 완료 응답에는 이번 작업에서 사용한 skill 이름을 포함한다.
- 백엔드 전용 rule과 skill은 `back/.agents/` 아래에 둔다.
- 프론트엔드 전용 rule은 `front/.agents/` 아래에 둔다.

## 공통 작업 흐름
구현 세부 흐름은 대상 영역의 `AGENTS.md`를 따른다.

1. 요청을 작업 유형과 대상 영역으로 분류한다. 백엔드 작업은 `back/AGENTS.md`, 프론트엔드 작업은 `front/AGENTS.md`를 읽고, 관련 rule을 확인한 뒤 필요한 skill을 선택한다.
2. issue 생성/시작, branch, commit, PR 요청은 `/.agents/skills/`의 해당 skill을 따른다.
3. 구현 후 commit 또는 PR을 만들 때는 변경 영역의 검증 결과를 확인하고 사용자에게 요약한다.
