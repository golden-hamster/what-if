---
name: plan
description: back/ 작업에서 구현 전 작업 계획을 작성한다. Codex가 범위 조사, 구현 계획 작성, 작업 분리, 위험 식별, 코드나 프로젝트 파일 편집 전 사용자 승인 게이트 준비가 필요할 때 사용한다.
---

# 계획 작성

## 목적
구현 전에 작업 목표, 현재 구조, 변경 범위, 검증 방법, 위험을 검토 가능한 형태로 정리한다.

## 사용 시점
- 기능 추가
- 동작 변경
- high-impact 변경
- issue 기반 작업
- 여러 파일이나 여러 계층에 걸친 버그 수정
- 사용자가 계획을 요청한 작업

작은 문서 수정, 단일 파일 수정, 명확한 단순 수정은 PLAN 없이 진행할 수 있다.

## 절차
1. 루트 `AGENTS.md`를 읽고 작업 대상 영역을 판단한다.
2. 대상이 `back/`이면 `back/AGENTS.md`를 읽는다. 아니면 이 skill을 적용하지 않는다.
3. `back/.agents/rules/`와 관련 skill을 읽는다.
4. 요청과 관련된 production code와 test를 조사한다.
5. `/.agents/templates/PLAN.md`를 사용해 `back/.agents/plans/<task>.md`를 작성한다.
   - issue 기반 작업의 `<task>`는 `issue-<number>-<branch-slug>` 형식을 사용한다.
   - `<branch-slug>`는 branch 이름의 작업 설명 부분을 사용한다. 예: `feat/#9-simulation-create` 또는 `simulation-create` -> `issue-9-simulation-create`
   - issue 없는 작업은 branch slug를 사용한다. 예: `refactor/service-cleanup` -> `service-cleanup`
6. 목표, 현재 구조, 변경안, 예상 파일, 검증 방법, 위험을 포함한다.
7. `Plan Review 적용 기준`에 해당하면 `plan-review` skill로 PLAN을 보완한다.
8. 사용자에게 최종 plan 요약과 plan path를 보여주고 승인을 기다린다.
9. 사용자가 plan을 확인하고 구현을 승인하면 작업 유형에 맞게 구현한다.

## Plan Review 적용 기준
다음 작업은 `plan-review` skill로 PLAN을 보완한다.

- high-impact 변경
- issue 기반 작업
- 사용자가 계획 검토를 요청한 작업
- PLAN 작성 중 요구사항, API 영향, 데이터 정합성, security 위험이 애매한 작업

## 작성 방식
- 계획은 기본적으로 한글로 작성한다.
- 짧고 검토 가능한 형태를 유지한다.
- checklist는 구현 순서를 명확히 할 때만 사용한다.
- 조사한 근거와 확인된 가정을 기준으로 작성한다.

## 산출물
plan은 로컬 작업 산출물이다. 기본 위치는 `back/.agents/plans/`이고 파일 이름은 `<task>.md` 형식을 사용한다.
같은 작업 단위의 REPORT도 같은 `<task>.md` 파일명을 사용한다.
