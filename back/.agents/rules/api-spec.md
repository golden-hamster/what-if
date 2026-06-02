# API 규격 규칙

## 목적
클라이언트와 백엔드 사이의 응답 형태, 상태 코드, 인증 요구사항을 안정적으로 유지한다.

## 기본 규칙
- status code와 payload shape 변경은 명시된 API 변경 범위에서만 수행한다.
- public API 규격 변경은 high-impact 변경으로 보고 사전 승인을 받는다.
- request/response DTO 이름과 의미 변경은 명시된 API 변경 범위에서만 수행한다.
- API 응답 wrapper를 도입하거나 변경할 때는 전체 API 일관성과 기존 클라이언트 영향을 계획에 남긴다.
- 예외 응답 공통 구조가 생기면 controller별 임시 응답보다 공통 exception handler를 우선한다.

## API 변경 시 기록
API를 추가하거나 변경할 때는 계획 또는 PR 본문에 다음을 남긴다.

- HTTP method와 path
- 인증 요구사항
- request parameter와 body
- response body와 status code
- 기존 클라이언트 영향

## 검토 체크
- 새 endpoint가 security policy와 일치하는가?
- nullable, empty, error case가 응답 관례와 맞는가?
- DTO 필드 이름과 의미가 클라이언트가 이해할 수 있게 안정적인가?
