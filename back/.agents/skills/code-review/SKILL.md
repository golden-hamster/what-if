---
name: code-review
description: 코드 변경을 버그와 회귀 위험 중심으로 리뷰한다. Codex가 diff, PR, 구현 품질, 위험 요인을 검토하는 리뷰 중심 작업을 요청받았거나, 구현 완료 후 self-review를 수행할 때 사용한다.
---

# 코드 리뷰

## 목적
변경된 코드에서 실제 버그, 회귀, 보안 위험, 데이터 무결성 문제, 누락된 테스트를 우선해서 찾는다.

## 공통 절차
1. diff 또는 사용자가 지정한 파일을 확인한다.
2. correctness, regression, security, data integrity, missing test를 우선한다.
3. 변경이 `AGENTS.md`와 관련 `back/.agents/rules/`를 지키는지 확인한다.
4. 관련이 있으면 API 규격, auth behavior, error handling을 검증한다.

## 작업 후 Self-review
- 구현과 검증이 끝난 뒤 변경 diff를 자체 검토한다.
- 발견한 문제는 현재 작업 범위 안에서 수정하고 필요한 검증을 다시 실행한다.
- 범위를 넘거나 사용자 승인이 필요한 문제는 사용자에게 보고한다.
- REPORT를 작성하는 작업이면 self-review 결과를 `최종 리뷰` 섹션에 기록한다.

## 명시적 리뷰 요청
- 사용자가 리뷰, PR 검토, diff 검토를 요청한 경우 findings를 먼저 보고한다.
- findings가 없으면 그 결론과 남은 test gap 또는 residual risk를 함께 말한다.

## 검토 관점
- Architecture: 변경이 module boundary와 layer flow를 지키는가?
- API 규격: response shape, status code, DTO 의미를 보존하는가?
- Security: authentication, authorization, secret handling, 민감 데이터 경계를 보존하는가?
- Database and Persistence: entity relationship, query, transaction, migration, test data 영향을 고려했는가?
- Domain Rules: terminology, invariant, state transition, business rule을 보존하는가?
- Test Strategy: test, build, manual check를 포함한 validation이 변경 layer와 맞는가?
- Scope and Rollback Risk: 변경 크기가 통제되어 있고, 되돌릴 수 있는가?
- Devil's Advocate: 더 단순한 대안, 누락된 scenario, 불필요한 복잡성이 있는가?

## 발견사항 작성 기준
각 finding에는 다음을 포함한다.

- Severity
- File과 line
- 왜 bug 또는 risk인지
- 실제로 실패할 수 있는 구체 scenario

## 제약
- 리뷰 공간은 실제 bug, 회귀, 보안, 데이터 무결성, 테스트 누락 risk에 집중한다.
- 제안은 집중된 수정 단위로 제한한다.
- 리뷰만 요청된 작업은 findings 보고로 마무리한다. 수정 요청이 이어지면 별도 구현 작업으로 처리한다.
