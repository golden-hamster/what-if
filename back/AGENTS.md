# AGENTS.md

## 적용 범위
이 문서의 지침은 `back/` 디렉터리와 그 하위 파일에 적용한다.

이 저장소는 루트 아래에 `front/`와 `back/`을 분리해 둔 구조다. Gradle 빌드는 루트가 아니라 `back/`에 있으므로, 백엔드 명령은 항상 `back/`을 기준으로 실행한다.

더 깊은 디렉터리에 별도의 `AGENTS.md`가 있으면 그 파일의 지침이 이 문서보다 우선한다.

## 작업 전 확인
백엔드 작업을 시작하기 전에 요청과 관련된 문맥을 먼저 확인한다.

- `AGENTS.md`
- `build.gradle`
- `settings.gradle`
- `src/main/resources/application.yaml`
- 관련 코드가 있는 `src/main/java`와 `src/test/java`
- `/.agents/skills/` 아래의 공통 workflow skill
- `back/.agents/skills/` 아래의 백엔드 전용 skill
- `back/.agents/rules/` 아래의 관련 rule

`docs/` 또는 `back/docs/`가 추가되어 있더라도, 사용자가 명시적으로 요청한 경우에만 개인 참고 문서로 읽거나 수정한다.

## Agent 문서 구조
공통 Agent 지침은 `/.agents/` 아래에 둔다. 백엔드 전용 Agent 문서는 `back/.agents/` 아래에 둔다.

권장 구조는 다음과 같다.

```text
.agents/
  skills/
  templates/

back/
  AGENTS.md
  .agents/
    rules/
    skills/
    plans/
    reports/
```

작업 보고서, 계획서, PR 본문 같은 산출물을 만들 때는 `/.agents/templates/`를 우선 사용한다. 백엔드 작업 산출물은 `back/.agents/plans/`와 `back/.agents/reports/` 아래에 두고 git에 포함하지 않는다.

PLAN과 REPORT는 같은 작업 식별자를 파일명으로 사용한다.

- issue 기반 작업은 `issue-<number>-<branch-slug>.md` 형식을 사용한다.
- `<branch-slug>`는 branch 이름의 작업 설명 부분을 사용한다. 예: `feat/#9-simulation-create` 또는 `simulation-create` -> `issue-9-simulation-create.md`
- issue 없는 작업은 branch slug만 사용한다. 예: `refactor/service-cleanup` -> `service-cleanup.md`

## AI 개발 워크플로우
issue, branch, commit, PR 작업은 루트 `AGENTS.md`의 공통 workflow를 따른다.

구현 작업은 기본적으로 다음 순서로 진행한다.

1. 요청과 issue를 확인한다.
   - 루트 `AGENTS.md`, `back/AGENTS.md`, 관련 rule과 skill을 읽는다.
   - issue 기반 작업이면 issue 본문과 comment를 확인한다.
   - 구현 범위, 성공 기준, 제외 범위, 도메인 규칙이 불명확하면 branch 생성 전에 사용자에게 질문한다.
2. 작업 branch를 준비한다.
   - issue, branch 작업은 루트 공통 workflow와 `/.agents/skills/branch`를 따른다.
   - 작업과 무관한 변경이 있으면 사용자 확인 전까지 섞지 않는다.
3. 현재 구조를 조사한다.
   - 관련 production code, test, migration, 설정 파일을 확인한다.
   - 기존 API, transaction, persistence, security 동작을 실제 코드 기준으로 파악한다.
4. PLAN을 작성하고 승인을 기다린다.
   - 기능 추가, 동작 변경, high-impact 변경, issue 기반 작업, 사용자가 계획을 요청한 작업은 `/.agents/skills/plan`을 사용한다.
   - `/.agents/skills/plan-review` 기준으로 PLAN을 검토한다.
   - 사용자에게 PLAN 요약과 path를 보여주고, 승인 전에는 구현하지 않는다.
5. 구현한다.
   - 승인된 범위 안에서 관련 rule과 skill을 따른다.
   - 테스트 작성 또는 재구성이 필요하면 `back/.agents/skills/testing`을 적용한다.
   - 기능 변경과 버그 수정은 가능한 한 Red -> Green -> Refactor 흐름을 따른다.
6. 검증한다.
   - 변경 영역에 가장 가까운 Gradle test 또는 build 명령을 실행한다.
   - 실패하면 원인을 수정하고 필요한 검증을 다시 실행한다.
7. self-review한다.
   - 구현과 검증 후 `back/.agents/skills/code-review` 기준으로 diff를 검토한다.
   - 발견한 문제는 현재 범위 안에서 수정하거나, 범위를 넘으면 사용자에게 보고한다.
8. REPORT를 갱신한다.
   - 구현 작업은 PLAN과 같은 작업 식별자를 사용해 `back/.agents/reports/<task>.md`에 결과, 최종 리뷰, Prompt Log를 한국어로 남긴다.
   - source code 변경이 있는 같은 작업 단위의 후속 요청은 기존 REPORT를 계속 갱신한다.
   - 사용자 요청 하나가 판단이나 산출물을 바꾸면 Prompt Log 항목 하나로 기록한다. 연속 질문이라도 요청 의도나 결정이 다르면 합치지 않는다.
   - API를 추가, 변경, 삭제하면 최종 API 규격을 함께 남긴다.
9. 완료를 보고한다.
   - 변경 내용, 실행한 검증, self-review 결과, REPORT path를 짧게 보고한다.

작은 문서 수정, 단일 파일 수정, 명확한 단순 수정은 별도 PLAN 없이 변경 범위와 검증 방법을 짧게 공유하고 진행할 수 있다.

## High-Impact 기준
다음 변경은 high-impact 변경으로 취급한다.

- 데이터베이스 스키마 변경
- 의존성 추가
- public API 규격 변경
- 인증 또는 권한 로직 변경
- 인프라 또는 배포 설정 변경
- 여러 모듈에 영향을 주는 큰 리팩터링

## 표준 명령
Windows:

```powershell
.\gradlew.bat bootRun
.\gradlew.bat test
.\gradlew.bat build
```

Unix:

```bash
./gradlew bootRun
./gradlew test
./gradlew build
```

루트에서 실행해야 한다면 먼저 `back/`으로 이동한다.

```powershell
cd back
.\gradlew.bat test
```

## 백엔드 기술 기준
- Spring Boot 3.5, Java 17, Gradle을 사용한다.
- 기본 패키지는 `com.goldenhamster.whatif`이다.
- source 변경은 원칙적으로 `src/main/java`, `src/main/resources`, `src/test/java`, `src/test/resources` 안에서 수행한다.
- 생성 산출물은 수정 대상에서 제외한다: `build/`, `bin/`, `.gradle/`.
- Gradle wrapper와 빌드 설정 이동은 명시 요청된 작업에서만 수행한다.

## 구현 규칙
- 변경은 작고 집중된 범위로 유지한다.
- 현재 작업 범위의 파일만 수정한다.
- 사용자가 만든 변경은 보존한다.
- 새 abstraction보다 현재 코드 구조와 Spring Boot 관례를 우선한다.
- Java 패키지 경로와 `package` 선언은 항상 일치시킨다.
- 계층을 나눌 때는 `Controller -> Service -> Repository` 흐름을 기본으로 한다.
- API 응답 형식, status code, security 정책 변경은 사용자가 요청한 범위에서만 수행한다.
- 예외 처리 공통 구조가 생기면 controller에서 직접 응답을 조립하기보다 공통 exception handler를 우선 사용한다.
- entity 상태 변경은 의도가 드러나는 method로 표현한다.

## 테스트 기준
- 백엔드 기능 변경과 버그 수정은 가능한 한 Red -> Green -> Refactor 흐름을 따른다.
- domain rule은 pure unit test로 검증한다.
- repository, query, JPA mapping은 `@DataJpaTest`를 우선 고려한다.
- service orchestration과 transaction/persistence 동작은 Spring integration test를 우선 고려한다.
- API, security, request/response 규격은 Spring Boot 기반 API test를 우선 고려한다.
- mock은 repository나 내부 service보다 외부 시스템, 외부 API, 시간, 랜덤성 같은 경계에 주로 사용한다.
- 변경한 영역에 맞는 최소 검증 명령을 실행하고 결과를 보고한다.

## 작업 추적
구현 작업 보고서는 PLAN과 같은 작업 식별자를 사용해 `back/.agents/reports/<task>.md`에 요청 단위의 로그를 남긴다.
source code 변경이 있는 같은 작업 단위의 후속 요청은 새 보고서를 만들지 않고 기존 REPORT를 계속 갱신한다.
API를 추가, 변경, 삭제하는 작업은 REPORT에 최종 API 규격을 함께 남긴다.
동작, 구조, 데이터 흐름, 비동기 처리, 성능 판단이 있는 작업은 Problem, Analyze, Action 관점의 설계 판단과 다이어그램을 함께 남긴다. 단순 수정에는 별도 설계 판단 섹션을 만들지 않는다.

- `User Request`: 작업에 직접 영향을 준 사용자 요청
- `Agent Interpretation`: 요청을 작업 기준으로 해석한 내용
- `작업 요약`: 해당 요청으로 실제 변경한 내용과 결정한 사항을 짧게 요약
- `Tool Use Log`: 파일 조회, 검색, 테스트, 빌드, git, 외부 문서 조회의 핵심 요약

Prompt Log에는 사용자 요청, 해석, 작업 요약, 도구 사용 결과의 안전한 요약을 한국어로 기록한다. file path, class name, command, API field 같은 식별자는 원문을 유지한다.
Prompt Log는 사용자 요청 단위로 나눈다. 같은 주제의 연속 대화라도 요구사항, 판단, 변경 대상이 달라지면 별도 항목으로 추가한다.

## 완료 체크리스트
1. 변경한 영역에 맞는 검증 명령을 실행한다.
2. 변경 목록이 현재 작업 범위의 source와 설정 파일 중심인지 확인한다.
3. 구현 작업은 백엔드 `code-review` skill 기준으로 self-review한다.
4. 구현 작업이면 같은 작업 단위의 REPORT를 갱신한다.
5. 무엇을 변경했고 어떤 검증을 실행했는지 보고한다.
