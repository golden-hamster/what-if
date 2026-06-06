---
name: branch
description: Git branch를 생성하거나 전환한다. 새 작업 branch 생성, issue 기반 branch naming, issue 없는 branch naming, dirty worktree 처리, branch 전환 또는 branch 이름 후보 제안을 요청받았을 때 사용한다.
---

# Branch

## 목적
현재 변경사항을 보존하면서 작업 목적에 맞는 branch를 안전하게 생성하거나 전환한다.

## 사전 조건
- branch 생성이나 전환 전에 `git status --short`와 현재 branch를 확인한다.
- 사용자나 다른 도구가 만든 변경은 보존한다.
- 현재 요청과 관련된 변경만 새 작업 branch에 포함한다.
- 요청 영역의 `.agents/plans/`와 `.agents/reports/` 아래의 작업 산출물만 변경되어 있으면 계속 진행할 수 있다.
- 그 외 modified, deleted, untracked file이 있으면 branch 생성 전에 변경 목록을 사용자에게 보고하고 승인, 분리, 보존 방식을 확인한다.

## Branch 이름
- issue 기반 작업은 `<type>/#<issue-number>-<short-slug>` 형식을 사용한다.
  - 예: `feat/#123-login-validation`
  - 예: `fix/#124-api-validation`
  - 예: `docs/#125-agent-workflow`
- issue가 없는 작업은 `<type>/<short-slug>` 형식을 사용한다.
  - 예: `docs/frontend-agent-setup`
  - 예: `chore/update-gradle-wrapper`
- `type`은 실제 작업 성격에 따라 고른다.
  - `feat`: 새 기능 또는 사용자/API 동작 추가
  - `fix`: 버그, 회귀, 잘못된 동작 수정
  - `refactor`: 동작 변경 없는 구조 개선
  - `test`: 테스트 추가, 테스트 재구성, 테스트 인프라 변경
  - `docs`: 문서만 변경
  - `chore`: 빌드, 설정, 의존성, 정리 작업
  - `ci`: CI/CD workflow 또는 배포 자동화 변경
- `<short-slug>`는 issue title이나 작업 목표를 바탕으로 영어 소문자와 hyphen으로 3~6단어 정도로 만든다.
- branch name에 `#`이 포함되면 shell command에서 항상 quote한다.

## 절차
1. 현재 branch를 확인한다: `git branch --show-current`.
2. 변경 상태를 확인한다: `git status --short`.
3. dirty worktree가 있으면 사전 조건에 따라 진행 가능 여부를 판단한다.
4. issue number가 있으면 issue 기반 형식으로 branch 이름을 만든다.
5. issue number가 없으면 issue 없는 형식으로 branch 이름을 만든다.
6. 사용자가 branch 생성까지 요청한 경우 `git switch -c '<branch-name>'`를 실행한다.
7. 기존 branch로 전환하는 경우 `git switch '<branch-name>'`를 실행한다.
8. 실행 후 현재 branch와 변경 상태를 다시 확인한다.

## 보고
branch 이름, 현재 branch, 처리한 dirty worktree 상태를 짧게 보고한다.
