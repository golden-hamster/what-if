---
name: issue-start
description: 기존 GitHub issue를 읽고 작업 시작 준비를 한다. Codex가 issue 번호나 URL을 받아 issue를 가져오고, 요구사항을 요약하고, 관련 코드를 조사하고, branch skill 기준으로 작업 branch를 준비하고, /.agents/templates/PLAN.md 기반 계획을 작성한 뒤 구현 전 사용자 승인을 기다려야 할 때 사용한다.
---

# Issue Start

## 목적
기존 GitHub issue를 검토된 구현 계획으로 바꾸고 사용자 승인을 기다린다.

## 사전 조건
- GitHub CLI `gh`를 우선 사용한다.
- `gh`가 없으면 사용자에게 GitHub CLI 설치와 `gh auth login` 실행을 안내한다.
- `gh`는 있지만 인증되지 않았으면 사용자에게 `gh auth login` 실행을 요청한다.
- GitHub 인증은 `gh auth login`으로 처리한다.
- 현재 repository에 GitHub remote가 있어야 한다. 없으면 사용자가 issue URL을 제공해야 한다.

## 절차
1. 루트 `AGENTS.md`를 읽고 작업 대상 영역을 판단한다.
2. 백엔드 작업이면 `back/AGENTS.md`, 프론트엔드 작업이면 `front/AGENTS.md`를 읽는다. 루트 공통 작업이면 루트 `AGENTS.md`를 기준으로 한다.
3. `.agents/skills/branch/SKILL.md`, `.agents/skills/plan/SKILL.md`, `.agents/skills/plan-review/SKILL.md`, 관련 rule을 읽는다.
4. issue 대상을 해석한다.
5. GitHub CLI 사용 가능 여부를 확인한다: `gh --version`, `gh auth status`.
6. issue를 가져온다.
7. issue context를 추출한다.
   - 목표와 사용자 가치
   - 요구사항과 acceptance criteria
   - label, assignee, milestone, state
   - comment의 중요한 논의
   - 모호한 점, blocker, out-of-scope 항목
8. 구현 범위, 성공 기준, 제외 범위, 도메인 규칙이 불명확하면 branch 생성 전에 사용자에게 1~3개 질문으로 확인한다.
9. 질문이 필요한 경우 답변을 받기 전까지 issue 내용을 임의로 보완하지 않고 branch와 plan을 만들지 않는다.
10. `branch` skill 기준으로 변경 상태를 확인하고, issue number와 issue title을 사용해 작업 branch 이름을 정한다.
11. branch 생성이 막히는 변경사항이 있으면 issue-start를 중단하고 사용자 확인을 기다린다.
12. tracked code를 수정하기 전에 작업 branch를 생성한다.
13. 계획 전에 관련 코드와 테스트를 조사한다.
14. `plan` skill과 `/.agents/templates/PLAN.md`를 사용해 요청 영역의 `.agents/plans/issue-<number>.md`를 작성한다.
15. `plan-review` 관점을 적용해 사용자에게 보여줄 준비가 될 때까지 plan을 갱신한다.
16. 최종 plan 요약을 보여주고, 구현 전 사용자 승인을 기다린다.

## Issue 해석 규칙
- issue body를 primary source of truth로 다룬다.
- 나중에 달린 comment는 요구사항 보완 또는 수정일 수 있다.
- 추론한 요구사항보다 명시된 acceptance criteria를 우선한다.
- 불명확한 요구사항은 먼저 사용자에게 질문한다. 답변이 없어도 계획을 만들 수 있는 낮은 위험의 항목만 plan에 ambiguity로 표시한다.
- issue에 민감 정보가 있으면 산출물에는 안전한 요약만 남긴다.

## Plan 요구사항
생성되는 plan에는 다음을 포함한다.

- GitHub issue number, title, URL
- 짧은 issue summary
- 요구사항과 acceptance criteria
- 존재하는 경우 label, assignee, milestone
- 생성하거나 사용할 작업 branch 이름
- 조사한 관련 코드 영역
- 제안 구현 범위
- validation strategy
- risk, ambiguity, approval need

## 실패 처리
- `gh` 설치 상태를 확인하고, 미설치 상태면 GitHub CLI 설치를 안내한다.
- 인증이 없으면 중단하고 `gh auth login` 실행을 안내한다.
- remote가 GitHub가 아니고 issue 번호만 제공되었으면 전체 issue URL 또는 `<owner>/<repo>`를 요청한다.
- issue를 찾을 수 없거나 접근할 수 없으면 command failure와 확인된 사실만 보고한다.

## 산출물
사용자가 다르게 요청하지 않으면 생성 plan은 한글로 작성한다.

사용자 응답은 다음만 간결하게 포함한다.

- issue title
- plan path
- 주요 risk
- 승인 필요 여부
