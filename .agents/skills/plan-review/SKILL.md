---
name: plan-review
description: 코딩 전에 기존 구현 계획을 리뷰하고 보완한다. Codex가 plan 승인, 보완, 반박, 정교화 요청을 받았거나 요청 영역의 .agents/plans 아래 계획 또는 high-impact 변경 계획을 검토해야 할 때 사용한다.
---

# 계획 리뷰

## 목적
구현 전 계획이 architecture, API 규격, security, data/state integrity, domain rule, UI 영향, test strategy, scope risk를 충분히 고려했는지 다각도로 검토한다.

## 절차
1. 제안된 plan과 최신 사용자 지시를 읽는다.
2. 루트 `AGENTS.md`를 읽고 작업 대상 영역을 판단한다.
3. 백엔드 작업이면 `back/AGENTS.md`, 프론트엔드 작업이면 `front/AGENTS.md`를 읽는다. 루트 공통 작업이면 루트 `AGENTS.md`를 기준으로 한다.
4. plan을 관련 rule 문서에 대조한다.
5. 요청과 관련된 코드, 테스트, 설정을 확인한다.
6. 아래 검토 관점으로 plan을 리뷰한다.
7. 문제가 있으면 plan을 수정한 뒤 다시 검토한다.
8. 집중해서 반영할 변경을 제안하거나 최종 plan으로 정리한다.

## 검토 관점
- Architecture: 요청 영역의 module boundary와 layer flow를 지키는가?
- API 규격: response shape, status code, DTO 의미, client 영향을 보존하는가?
- Security: authentication, authorization, secret handling, IDOR risk를 검토했는가?
- Database and Persistence: backend 변경이면 entity relationship, migration, query behavior, transaction boundary, test data 영향을 고려했는가?
- Frontend and UI: frontend 변경이면 화면 상태, 접근성, 반응형, 실제 데이터 표시 규칙을 고려했는가?
- Domain Rules: 용어, invariant, business rule, state transition이 모든 read/write path에서 유지되는가?
- Test Strategy: validation이 변경 layer와 맞고, backend 작업은 필요한 경우 실패하는 테스트를 먼저 계획하는가?
- Scope and Rollback Risk: review 가능한 크기인가, 안전한 순서로 나뉘었는가, 필요하면 되돌릴 수 있는가?
- Devil's Advocate: 더 단순한 plan, 숨은 가정, 누락된 scenario, 위험한 구현 순서, 불필요한 복잡성이 있는가?

## Severity Guide
- CRITICAL: security exposure, data corruption/loss, authentication/authorization 파손, 승인 없는 public API 규격 파손을 일으킬 수 있다.
- HIGH: 사용자에게 보이는 버그, 필요한 테스트 누락, DB/query/transaction 실패, 고위험 구현 순서를 일으킬 가능성이 높다.
- MEDIUM: validation이 불완전하거나, ownership이 불명확하거나, edge case가 빠졌거나, 관리 가능한 모호성이 있다.
- SUGGESTION: plan을 더 단순하게, 명확하게, 단계적으로 만들 수 있다.
- GOOD: 유지할 만한 좋은 결정, 잘 제한된 risk, 의미 있는 validation이 있다.

## 리뷰 기준
- 목표가 명확하다.
- 현재 동작을 실제로 조사했다.
- 구현이 review 가능한 크기다.
- API, auth, database, dependency, infrastructure risk가 드러나 있다.
- validation command가 변경 영역과 맞다.
- DTO나 API type이 바뀔 때 클라이언트 영향이 고려되어 있다.
- backend 구현 계획은 behavior 변경 시 의도한 test layer와 TDD 순서를 포함한다.
- frontend 구현 계획은 필요한 브라우저 확인, 화면 상태, 반응형 검증을 포함한다.
- unresolved ambiguity를 추측하지 않고 명시한다.

## 산출물
plan 자체를 수정한 뒤, 사용자에게는 최종 plan 요약과 plan path를 제시한다.

문제가 남아 있으면 blocking issue부터 말한다. plan이 준비되었으면 의미 있는 caveat만 포함한다.
