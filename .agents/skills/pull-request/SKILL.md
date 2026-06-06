---
name: pull-request
description: 구현과 commit 이후 GitHub Pull Request를 준비하거나 생성한다. Codex가 PR 제목/본문 작성, issue 연결, branch push, gh pr create 실행, draft 또는 ready PR 생성을 요청받았을 때 사용한다.
---

# Pull Request 준비

## 목적
현재 branch의 commit들을 검토 가능한 Pull Request로 정리하고, 필요한 경우 GitHub CLI로 PR을 생성한다.

## 사전 조건
- PR은 `main` 같은 base branch가 아니라 작업 branch에서 만든다.
- commit되지 않은 tracked 변경이 있으면 PR 생성 전에 사용자에게 보고한다.
- GitHub CLI `gh`를 우선 사용한다.
- `gh`가 없거나 인증되지 않았으면 설치 또는 `gh auth login` 안내를 하고 PR 생성을 중단한다.
- GitHub 인증은 `gh auth login`으로 처리한다.

## 절차
1. 현재 branch를 확인한다: `git branch --show-current`.
2. 변경 상태를 확인한다: `git status --short`.
3. base branch와 remote를 확인한다: `git remote -v`.
4. PR에 포함될 commit을 확인한다.
5. 필요한 검증이 완료되었는지 확인한다.
6. `/.agents/templates/PR.md`를 기준으로 PR body를 작성한다.
7. branch가 remote에 없으면 push한다.
8. 사용자가 PR 생성을 요청하면 `gh pr create`를 사용한다.
9. 생성된 PR URL, draft 여부, base/head branch, 검증 결과를 사용자에게 보고한다.

## PR Title
- PR title은 전체 issue 또는 branch의 대표 성격을 따른다.
- 기본 형식은 `<type>: 한글 요약`을 사용한다.
- `type`은 branch type 또는 issue의 대표 성격으로 고른다.

## PR Body
`/.agents/templates/PR.md` 구조를 사용한다.

- 개요: 변경 목적과 사용자 영향
- 상세 내용: 주요 구현 내용과 중요한 설계 선택
- 영향 범위: API 규격, 인증/권한, 데이터베이스, 프론트엔드, 백엔드 영향
- 참고: 남은 위험, 후속 작업, 리뷰 포인트
- PR 본문에는 변경 이유와 중요한 trade-off를 요약한다.
- 오래 유지되어야 하는 구조, 도메인, 제품 판단은 별도 문서가 있을 때 해당 문서로 옮기고 PR에는 필요한 요약만 남긴다.

## Issue 연결
- PR이 issue를 완료하면 body의 마지막 섹션인 `참고`에 `Closes #<issue-number>`를 남긴다.
- 관련만 있고 자동 종료하면 안 되는 경우 `참고`에 `Refs #<issue-number>`를 사용한다.

## Draft / Ready 기준
- 검증이 끝났고 사용자가 ready PR을 요청하면 ready PR로 만든다.
- 검증이 일부 남았거나 사용자가 초안 요청을 하면 draft PR로 만든다.
- 사용자가 명확히 말하지 않았고 남은 위험이 있으면 draft PR을 우선한다.

## 제약
- PR 본문은 민감 정보 없는 요약만 포함한다.
- unrelated commit이나 변경이 섞여 있으면 PR 생성 전에 사용자에게 보고한다.
