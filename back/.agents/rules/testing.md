# Testing 규칙

## 목적
변경 범위에 맞는 검증 실행과 보고 기준을 정의한다.

테스트 설계, 테스트 코드 작성 방식, TDD 세부 절차는 `.agents/skills/testing/SKILL.md`를 따른다.

## 공통 규칙
- 변경한 영역에 가장 가까운 검증을 실행한다.
- 테스트 코드를 작성하거나 수정할 때는 `.agents/skills/testing/SKILL.md`를 따른다.
- 실패한 검증은 원인을 확인하고, 해결하지 못한 경우 실패 원인과 남은 위험을 보고한다.
- 실행하지 못한 검증은 생략 이유와 남은 위험을 보고한다.
- 문서만 바꾼 경우 애플리케이션 테스트는 생략할 수 있다. 이 경우 문서 구조, 참조 경로, diff 확인처럼 변경에 맞는 검증을 수행한다.
- 검증 후 수정 대상은 source와 설정 파일로 제한한다.

## 검증 명령

### 백엔드
- 백엔드 테스트 또는 동작 변경: `cd back && .\gradlew.bat test`
- 백엔드 빌드 설정, 의존성, 전역 설정 변경: `cd back && .\gradlew.bat build`
- Unix 환경에서는 `cd back && ./gradlew test` 또는 `cd back && ./gradlew build`를 사용한다.

### 전체
- 루트는 Gradle build가 아니므로 전체 확인도 백엔드 변경은 `back/`에서 실행한다.
- 프론트엔드가 추가되기 전까지 backend 검증 명령을 기준으로 한다.

## TestTags 기준
- 테스트 규모가 커져 tag 분리가 필요할 때만 `src/test/java/com/goldenhamster/whatif/support/TestTags.java`를 추가한다.
- tag 값은 Gradle filter와 맞도록 lowercase 문자열을 사용한다: `unit`, `integration`, `e2e`.
- `fastTest`와 `e2eTest` task는 E2E test가 생겼거나 suite 분리가 실제로 필요할 때만 추가한다.

## 보고 기준
- 실행한 검증 명령과 결과를 보고한다.
- `REPORT.md`를 작성하는 작업이면 검증 결과를 `검증 결과` 섹션에 기록한다.
- 검증 실패를 수정하지 못한 경우 실패 원인, 남은 위험, 후속 조치를 기록한다.
- 검증을 생략한 경우 생략 이유를 기록한다.
