# 작업 보고

보고서는 기본적으로 한국어로 작성한다. file path, class name, command, API field 같은 식별자는 원문을 유지한다.

## 1. 변경한 파일
- `path/to/file`: 변경 요약

## 2. 주요 구현 내용
무엇을 왜 바꿨는지 파일 또는 영역별로 정리한다.

## 3. API 변경 사항
API 추가, 변경, 삭제가 있을 때만 이 섹션을 남기고 최종 API 규격을 적는다.

- Method / Path:
- 인증 요구사항:
- Request:
- Response:
- Status code:
- Error response:
- 기존 클라이언트 영향:

## 4. 계획 대비 변경 사항
초기 계획과 달라진 점이 있으면 이유와 함께 적는다. 없으면 `없음`으로 적는다.

## 5. 최종 리뷰

### 결론
- 승인 가능 / 수정 후 승인 / 보류
- 한 줄 요약:

### CRITICAL
- [영역] 문제 설명 + 수정 제안

### HIGH
- [영역] 문제 설명 + 수정 제안

### MEDIUM
- [영역] 문제 설명 + 수정 제안

### SUGGESTION
- [영역] 제안 사항

### GOOD
- [영역] 긍정적 평가

### 검토 관점
해당 없는 항목은 삭제한다.

- Architecture: 모듈 경계, 레이어 흐름, 구조 일관성
- API 규격: 응답 형태, status code, DTO 영향
- Security: 인증, 권한, secret 처리, 민감 데이터 노출 위험
- Database and Persistence: entity 관계, query, transaction, migration, 테스트 데이터 영향
- Frontend and UI: 화면 상태, 접근성, 반응형, 실제 데이터 표시 규칙
- Domain Rules: 용어, 불변식, 상태 전이, 비즈니스 규칙
- Test Strategy: 변경 범위에 맞는 테스트, build, 수동 확인
- Scope and Rollback Risk: 변경 크기, 단계 분리, 되돌리기 난이도
- Devil's Advocate: 더 단순한 대안, 누락된 시나리오, 과한 복잡성

## 6. 남은 위험
아직 확인하지 못한 부분, 리뷰가 필요한 부분, 운영상 주의점을 적는다.

## 7. 후속 제안
선택 사항. 이번 작업 범위를 넘는 개선 아이디어가 있을 때만 적는다.

## 8. Prompt Log

같은 작업 단위의 후속 요청은 이 파일에 계속 누적한다.

### 1. YYYY-MM-DD HH:mm

#### User Request
> 작업에 직접 영향을 준 사용자 요청 원문

#### Agent Interpretation
- 사용자 요청을 작업 기준으로 해석한 내용
- 작업 중 해석이 바뀌면 갱신한 내용

#### Tool Use Log
| 순서 | 시간 | 도구 | 목적 | 명령/대상 | 결과 요약 |
| --- | --- | --- | --- | --- | --- |
| 1 | YYYY-MM-DD HH:mm | shell | 예: 관련 파일 탐색 | `rg --files` | 확인한 파일 또는 판단 근거 요약 |

작성 기준:
- 같은 작업 단위의 후속 요청은 `### 2. YYYY-MM-DD HH:mm`처럼 새 항목으로 계속 누적한다.
- 해당 요청을 처리하기 위해 수행한 파일 조회, 검색, 테스트, 빌드, git, 외부 문서 조회를 `Tool Use Log`에 남긴다.
- 명령 또는 대상과 결과 요약을 남긴다.
- Prompt Log에는 민감 정보 없는 요청과 도구 사용 결과 요약만 기록한다.
