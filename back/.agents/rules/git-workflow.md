# Git Workflow 규칙

## 목적
변경 파일을 안전하게 다루고, 커밋과 PR에 필요한 정보를 일관되게 남긴다.

## 작업 중 규칙
- `git status --short`로 변경 범위를 자주 확인한다.
- 저장소의 git repository 상태를 확인하고, commit/branch/PR 가능 여부를 보고한다.
- 사용자나 다른 도구가 만든 변경은 보존한다.
- 현재 작업과 관련된 변경만 포함한다.
- generated output과 로컬 설정 파일은 커밋 대상에서 제외한다.
- `.agents/plans/`와 `.agents/reports/` 아래의 작업 산출물은 로컬 전용으로 취급한다.

## Branch 생성 규칙
- GitHub issue 기반 작업은 tracked code를 수정하기 전에 작업 branch를 만든다.
- branch를 만들기 전에 `git status --short`로 기존 변경을 확인한다.
- 관련 없는 tracked 변경은 사용자에게 먼저 보고하고 현재 작업과 분리한다.
- issue 기반 branch 이름은 `<type>/#<issue-number>-<short-slug>` 형식을 사용한다.
  - 예: `feat/#123-login-validation`
  - 예: `fix/#124-api-validation`
  - 예: `docs/#125-agent-workflow`
- issue가 없는 작업은 `<type>/<short-slug>` 형식을 사용한다.
- `type`은 `feat`, `fix`, `refactor`, `test`, `docs`, `chore`, `ci` 중에서 고른다.
- `feat`: 새 기능 또는 사용자/API 동작 추가
- `fix`: 버그, 회귀, 잘못된 동작 수정
- `refactor`: 동작 변경 없는 구조 개선
- `test`: 테스트 추가, 테스트 재구성, 테스트 인프라 변경
- `docs`: 문서만 변경
- `chore`: 빌드, 설정, 의존성, 정리 작업
- `ci`: CI/CD workflow 또는 배포 자동화 변경
- `<short-slug>`는 issue title이나 작업 목표를 바탕으로 영어 소문자와 hyphen으로 3~6단어 정도로 만든다.
- branch name에 `#`이 포함되면 shell command에서 항상 quote한다.

## 커밋 전 확인
- 의도한 파일만 변경되었는가?
- 삭제 파일이 모두 이번 작업 범위에 포함되는가?
- 관련 검증을 실행했는가?
- 실행하지 못한 검증의 이유가 정리되어 있는가?

## Commit Message 규칙
- 기본 형식은 `<type>: <summary>`를 사용한다.
- issue 기반 작업은 `<type>(<scope>): <summary> (#<issue-number>)`를 우선 사용한다.
- `type`은 commit의 실제 변경 성격으로 고른다.
- `<summary>`는 변경 목적을 한글로 짧게 설명하고 마침표 없이 끝낸다.
- `scope`는 영향을 받는 기능, 도메인, 모듈을 짧은 영어 소문자로 쓴다.
- commit body가 필요하면 한글로 작성한다.
- 한 commit에는 하나의 논리적 변경만 담는다.
- commit body 작성 여부는 `.agents/skills/commit/SKILL.md`의 Commit Body 기준을 따른다.
- `type`, `scope`, issue number, file path, class name, API field, command 같은 식별자는 영어를 유지한다.

## Commit 분리 기준
다음 변경은 별도 commit으로 분리한다.

- agent 문서, skill, rule 변경과 애플리케이션 코드 또는 테스트 코드
- production code 변경과 단순 coverage 보강 test
- test infrastructure 변경과 실제 test case 대량 추가
- 서로 다른 test layer의 대량 변경
- formatting, rename, refactor와 behavior change
- CI/CD, 배포, 의존성, 설정 변경과 feature/test/docs 변경
- DB schema migration과 애플리케이션 feature, service logic, API 변경

bug fix의 regression test처럼 같은 behavior를 증명하는 test와 production fix는 한 commit에 둘 수 있다.
DB schema 변경은 별도 commit으로 먼저 분리한다. 기능 구현에 필요한 migration이라면 `feat(db): ... (#issue)` 형식을 우선 사용하고, DB 제약 자체를 검증하는 repository 또는 migration test는 같은 DB commit에 포함할 수 있다.

## PR 본문 기준
PR 본문에는 일반 변경 이유와 트레이드오프를 남긴다. 오래 유지되어야 하는 구조, 도메인, 제품 판단은 별도 문서가 있을 때 해당 문서로 옮긴다.
