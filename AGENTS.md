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
- branch, issue, plan, commit, PR 같은 공통 workflow는 `/.agents/skills/`를 따른다.
- branch 이름은 `branch` skill의 `<type>/#<issue-number>-<short-slug>` 형식을 따른다.
- 작업 완료 응답에는 이번 작업에서 사용한 skill 이름을 포함한다.
- PLAN, REPORT, PR 본문 템플릿은 `/.agents/templates/`를 사용한다.
- 작업 계획과 보고서는 요청 영역의 `.agents/plans/`, `.agents/reports/` 아래에 둔다.
- 백엔드 전용 rule과 skill은 `back/.agents/` 아래에 둔다.
- 프론트엔드 전용 rule은 `front/.agents/` 아래에 둔다.

## Agent 작업 흐름
구현 작업은 기본적으로 다음 순서로 진행한다.

1. 요청을 작업 유형과 대상 영역으로 분류한다. 백엔드 작업은 `back/AGENTS.md`, 프론트엔드 작업은 `front/AGENTS.md`를 읽고, 관련 rule을 확인한 뒤 필요한 skill을 선택한다.
2. issue 생성/시작, branch, commit, PR 요청은 `/.agents/skills/`의 해당 skill을 따른다.
3. 기능 추가, 동작 변경, high-impact 변경, issue 기반 작업, 사용자가 계획을 요청한 작업은 `plan` skill을 사용한다.
4. 사용자가 구현을 승인하면 해당 영역의 `AGENTS.md`와 rule에 따라 작업한다.
5. 구현 후 변경 범위에 맞는 검증을 실행하고 self-review한다.
6. 구현 작업은 해당 영역의 `.agents/reports/<task>.md`에 결과, 최종 리뷰, Prompt Log를 한국어로 기록한다.

작은 문서 수정, 단일 파일 수정, 명확한 단순 수정은 별도 PLAN 없이 변경 범위와 검증 방법을 짧게 공유하고 진행할 수 있다.

## High-Impact 기준
다음 변경은 high-impact 변경으로 취급한다.

- 데이터베이스 스키마 변경
- 의존성 추가
- public API 규격 변경
- 인증 또는 권한 로직 변경
- 인프라 또는 배포 설정 변경
- 여러 모듈에 영향을 주는 큰 리팩터링
- 사용자에게 보이는 주요 UI 흐름 변경
