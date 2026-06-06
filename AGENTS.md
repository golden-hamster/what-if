# AGENTS.md

## 적용 범위
이 문서는 프로젝트 루트와 전체 구조 판단에 적용한다.

이 저장소는 루트 아래에 `front/`와 `back/`을 분리해 둔 구조다.

## 작업 라우팅
- 백엔드 작업은 `back/AGENTS.md`를 읽고 그 지침을 따른다.
- Gradle 빌드는 루트가 아니라 `back/`에 있으므로 백엔드 명령은 `back/` 기준으로 실행한다.
- 프론트엔드 작업은 `front/AGENTS.md`가 추가되면 그 지침을 따른다.
- 루트 공통 설정, repository 구조, gitignore, 공통 Agent 문서 구조를 바꾸는 작업은 이 문서와 관련 하위 `AGENTS.md`를 함께 확인한다.

## Agent 작업 지침
- 전체 프로젝트 공통 Agent 지침은 `/.agents/` 아래에 둔다.
- branch, issue, plan, commit, PR 같은 공통 workflow는 `/.agents/skills/`를 따른다.
- branch 이름은 `branch` skill의 `<type>/#<issue-number>-<short-slug>` 형식을 따른다.
- 작업 완료 응답에는 이번 작업에서 사용한 skill 이름을 포함한다.
- PLAN, REPORT, PR 본문 템플릿은 `/.agents/templates/`를 사용한다.
- 작업 계획과 보고서는 요청 영역의 `.agents/plans/`, `.agents/reports/` 아래에 둔다.
- 백엔드 전용 rule과 skill은 `back/.agents/` 아래에 둔다.
- 프론트엔드 전용 rule과 skill이 필요해지면 `front/.agents/`와 `front/AGENTS.md`를 추가한다.
