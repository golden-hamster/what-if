---
name: testing
description: backend 중심 테스트 전략과 TDD workflow를 다룬다. Codex가 테스트 작성, 교체, 개선, 테스트 suite 재구성, domain/repository/service/API 테스트 선택, TestTags와 fastTest/e2eTest 분리, fixture 도입, regression test 작성, backend 동작 변경 후 테스트 갱신을 수행할 때 사용한다.
---

# 테스트 전략

## 목표
실제 regression을 잡는 high-signal test를 작성한다. domain test는 순수하고 빠르게 유지하고, repository/service test는 실제 persistence를 사용하며, API flow는 HTTP/security까지 포함한다. mock은 외부 시스템에 제한적으로 사용한다.

## 시작 절차
1. production code, 주변 test, `AGENTS.md`, 관련 API/security rule을 읽는다.
2. 코드를 작성하기 전에 behavior, risk, test layer를 식별한다.
3. 편집 전에 scope를 말한다. 변경 파일, test layer, validation command, risk를 포함한다.
4. 서로 다른 test layer는 별도 class로 분리한다.
5. 요청된 test scope 밖의 넓은 rewrite를 피한다.

## TDD Workflow
- 백엔드 기능 구현과 bug fix는 Red -> Green -> Refactor를 우선한다.
- 한 번에 하나의 behavior 또는 edge case만 다룬다.
- Red: 가장 낮고 의미 있는 layer에 실패하는 test를 먼저 작성한다.
- Red 확인: `cd back && .\gradlew.bat test --tests ClassName` 또는 더 좁은 `--tests "ClassName.method_name"`로 실패를 확인한다.
- Green: 현재 실패 test를 통과시키는 최소 구현만 한다.
- Refactor: 전체 관련 test가 green일 때만 구조를 정리한다.
- bug fix는 bug를 재현하는 test를 먼저 작성한다.

## 기본 Backend 테스트 정책
- service test에서 repository를 기본적으로 mock하지 않는다.
- application/service integration test에서 내부 service를 기본적으로 mock하지 않는다.
- mock은 외부, 느림, 비결정적, 제어 불가능한 dependency에 사용한다.
- service behavior가 persistence나 orchestration에 의존하면 real repository, real internal service, real transaction, H2 test DB를 사용한다.
- Mockito-only service test는 대상 logic이 pure branching 또는 collaborator decision이고 Spring integration test가 신뢰를 거의 추가하지 않을 때 사용한다.

## Test Tag와 Gradle Task
- test suite가 커져 suite 분리가 실제로 필요할 때 backend test에는 layer tag를 붙인다.
  - domain unit test, pure Mockito unit test: `@Tag(TestTags.UNIT)`
  - repository/service integration test: `@Tag(TestTags.INTEGRATION)`
  - HTTP/security API E2E test: `@Tag(TestTags.E2E)`
- `TestTags`를 추가할 때는 `src/test/java/com/goldenhamster/whatif/support/TestTags.java`에 둔다.
- tag 값은 Gradle filter와 맞도록 lowercase 문자열을 유지한다: `unit`, `integration`, `e2e`.
- API E2E test가 생기거나 suite가 느려지면 Gradle에 task 분리를 추가한다.

```gradle
tasks.register('fastTest', Test) {
    useJUnitPlatform { excludeTags 'e2e' }
}

tasks.register('e2eTest', Test) {
    useJUnitPlatform { includeTags 'e2e' }
}
```

- `test` task는 전체 test를 계속 실행하게 둔다.
- 개발 중 빠른 확인은 `.\gradlew.bat fastTest`, HTTP/security 규격 확인은 `.\gradlew.bat e2eTest`, 최종 확인은 `.\gradlew.bat test`를 사용한다.
- task가 아직 없고 이번 작업이 task 추가 범위가 아니면 `.\gradlew.bat test`로 검증한다.

## Test Layer 결정

### 1. Domain Unit Test
Spring이 필요 없는 entity/domain invariant와 state transition에 사용한다.

사용 대상:
- `create`, `of` 같은 factory method
- entity update method
- status transition
- validation과 boundary rule

### 2. Repository Integration Test
repository 동작은 `@DataJpaTest`를 우선 고려한다.

필수 대상:
- custom `@Query` method
- 조건이 여러 개인 method-name query
- paging, sorting, filtering
- uniqueness와 relationship 동작
- `@Modifying` update/delete query

Repository test는 custom query, relationship, constraint, paging, sorting처럼 regression 가치가 있는 동작에 집중한다.

### 3. Service Integration Test
service behavior가 persistence나 orchestration에 의존하면 real repository, real internal service, real transaction, test DB를 사용한다.

사용 대상:
- 실제 save/update/delete 결과
- transaction과 dirty checking
- 여러 repository가 얽힌 application flow
- DB state 기반 duplicate detection
- 저장된 ownership/role state에 의존하는 permission check

이 test에서 mock은 외부 dependency에만 사용한다. repository와 내부 service는 real bean을 우선한다.

### 4. API E2E / Security Test
controller mapping, serialization, validation, authentication, authorization, 응답 규격이 중요하면 HTTP layer test를 사용한다.

사용 대상:
- 인증이 필요한 API
- request validation
- response status와 body shape
- auth endpoint
- 중요한 happy path와 high-value failure

API test는 집중된 범위로 유지한다. service edge case는 service layer test에 둔다.

### 5. Controller 요청/응답 Test
사용자가 lightweight controller 요청/응답 test를 명시적으로 원하거나 기존 파일 스타일을 보존해야 할 때 standalone MockMvc를 사용할 수 있다.

사용 대상:
- status code
- JSON response shape
- request validation failure
- 공통 exception handler를 통한 exception mapping

standalone MockMvc는 security filter chain 동작보다 controller 요청/응답 규격을 검증하는 데 사용한다.

### 6. 예외적 Mockito Unit Test
DB state가 핵심이 아니고 Spring test가 대부분 ceremony라면 Mockito service test를 제한적으로 사용한다.

허용 사례:
- external client success/failure handling
- persistence risk가 없는 pure branch logic
- external boundary에 대한 collaborator call/no-call behavior

repository query, JPA mapping, transaction, dirty checking, cascade, DB constraint는 repository 또는 service integration test로 검증한다.

## 이름과 스타일
- Spring 없이 대상 class만 검증하는 unit test는 `{TargetClass}Test` 형식을 사용한다.
- Spring context, 실제 repository, transaction, test DB를 사용하는 service test는 `{TargetClass}IntegrationTest` 형식을 사용한다.
- repository test는 `{Repository}Test` 형식을 사용한다.
- HTTP/security까지 검증하는 API test는 `{Feature}ApiE2ETest` 형식을 사용한다.
- test fixture는 `{Entity}Fixture` 형식을 사용한다.
- 작성하거나 수정하는 test는 한글 method name과 underscore를 우선한다.
- class level에는 `@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)`를 사용한다.
- Given-When-Then comment는 스캔에 도움이 될 때 사용한다.
- AssertJ를 우선한다: `assertThat`, `assertThatThrownBy`, `assertThatCode`.
- null, empty, blank, boundary, enum/status, validation matrix에는 parameterized test를 사용한다.
- 각 test는 독립적이어야 한다.

좋은 예시:

```java
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class UserServiceIntegrationTest {

    @Test
    void 사용자_생성_결과가_DB에_저장된다() {
        // ...
    }
}
```

## Fixture와 Test Data
- 같은 entity/request 생성 코드가 여러 test class 또는 2개 이상의 test에서 반복되면 fixture를 도입한다.
- fixture는 test source root 아래에 둔다. 예: `fixture/UserFixture.java`.
- fixture는 유효한 기본값을 제공하고, test가 중요한 값만 override하게 만든다.
- unique 제약이나 test 간 충돌 가능성이 있는 값은 fixture에서 고유하게 만든다.
- fixture를 사용하더라도 test의 핵심 조건은 test method 안에서 드러나게 한다.

## DatabaseCleaner
- API E2E처럼 full Spring context와 실제 DB를 쓰는 test가 많아져 `deleteAll()` 순서가 반복되거나 FK 관계로 불안정해지면 `DatabaseCleaner`를 도입한다.
- `DatabaseCleaner`는 test source에 두고, JPA metamodel에서 table 이름을 수집한 뒤 referential integrity를 잠시 끄고 truncate한다.
- E2E test는 `@BeforeEach`에서 `databaseCleaner.clean()`으로 시작한다.
- service integration test는 기본적으로 `@Transactional` rollback을 우선한다.
- cleaner는 test DB 상태 초기화만 담당한다.

## 커버리지 전략
- 사용자 동작, 도메인 규칙, 회귀 위험을 검증하는 테스트를 우선한다.
- success, representative failure, permission/auth, validation, boundary case를 가장 낮고 유용한 layer에서 검증한다.
- service integration은 business orchestration과 persistence를, API test는 HTTP/security/응답 규격을 검증한다.
- bug fix는 먼저 bug를 재현하는 test를 가장 작고 의미 있는 layer에 추가한다.

## 프로젝트 검증
- 변경한 영역에 가장 가까운 검증을 실행한다.
- backend test 변경: `cd back && .\gradlew.bat test`.
- backend build 설정, 의존성, 전역 설정 변경: `cd back && .\gradlew.bat build`.
- Unix 환경에서는 `cd back && ./gradlew test` 또는 `cd back && ./gradlew build`를 사용한다.
- 문서만 바꾼 경우 애플리케이션 테스트는 생략할 수 있다. 이 경우 문서 구조, 참조 경로, diff 확인처럼 변경에 맞는 검증을 수행한다.
- 검증 후 수정 대상은 현재 작업 범위의 source와 설정 파일 중심으로 유지한다.
- 실행한 검증 명령과 결과를 사용자에게 보고한다.
- validation을 실행할 수 없으면 정확한 이유와 검증되지 않은 risk를 보고한다.
- 검증 실패를 수정하지 못한 경우 실패 원인, 남은 위험, 후속 조치를 보고한다.
