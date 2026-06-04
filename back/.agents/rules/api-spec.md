# API 규격 규칙

## 목적
클라이언트와 백엔드 사이의 응답 형태, 상태 코드, 인증 요구사항을 안정적으로 유지한다.

## 기본 규칙
- status code와 payload shape 변경은 명시된 API 변경 범위에서만 수행한다.
- public API 규격 변경은 high-impact 변경으로 보고 사전 승인을 받는다.
- request/response DTO 이름과 의미 변경은 명시된 API 변경 범위에서만 수행한다.
- API 응답 wrapper를 도입하거나 변경할 때는 전체 API 일관성과 기존 클라이언트 영향을 계획에 남긴다.
- 예외 응답 공통 구조가 생기면 controller별 임시 응답보다 공통 exception handler를 우선한다.

## 공통 응답
- 모든 API response body는 `ApiResponse<T>`를 사용한다.
- response body field는 `code`, `message`, `data`만 둔다.
- `code`는 HTTP status code와 일치시킨다.
- 성공 응답은 `ApiResponse.ok(data)`, `ApiResponse.created(data)`처럼 의미가 드러나는 factory method를 사용한다.
- 실패 응답은 공통 exception handler에서 `ApiResponse.error(status, message)`로 반환한다.
- 실패 응답의 `data`는 `null`을 기본으로 한다.
- 별도 error wrapper나 body 안의 `HttpStatus` 객체 노출은 API 규격 변경으로 보고 사전 승인 후 적용한다.

## API 변경 시 기록
API를 추가하거나 변경할 때는 계획과 REPORT에 다음을 남긴다. PR 본문은 PR template 범위 안에서 필요한 요약만 남긴다.

- HTTP method와 path
- 인증 요구사항
- request parameter와 body
- response body와 status code
- error response
- 기존 클라이언트 영향

## 검토 체크
- 새 endpoint가 security policy와 일치하는가?
- nullable, empty, error case가 응답 관례와 맞는가?
- DTO 필드 이름과 의미가 클라이언트가 이해할 수 있게 안정적인가?
