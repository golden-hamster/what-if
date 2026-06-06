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

## AI 개발 워크플로우
기본 작업 흐름은 다음을 따른다.

1. 사용자의 요청을 작업 유형으로 분류하고 필요한 skill을 선택한다.
2. 새 GitHub issue를 작성하거나 생성하는 작업이면 `issue-create` skill을 사용한다.
3. 기존 GitHub issue 기반 작업이면 `issue-start` skill로 issue를 조회하고 요구사항을 정리한다.
4. 기능 추가, 버그 수정, high-impact 변경, 사용자가 계획을 요청한 작업은 `plan` skill과 `/.agents/templates/PLAN.md`를 사용해 계획을 작성한다.
5. high-impact 변경이거나 계획 검토 요청이 있으면 `plan-review` skill로 보완한다.
6. plan이 필요한 작업은 최종 plan 요약과 plan path를 사용자에게 보여주고 승인을 기다린다.
7. 사용자가 plan을 확인하고 구현을 승인하면 `AGENTS.md`와 관련 rule을 따라 구현한다.
8. 테스트 작성 또는 재구성이 필요하면 백엔드 `testing` skill을 적용한다.
9. 구현과 검증 후 백엔드 `code-review` skill로 변경 diff를 self-review한다.
10. 구현 작업은 `/.agents/templates/REPORT.md`를 사용해 `back/.agents/reports/<task>.md`에 결과, 최종 리뷰, Prompt Log를 한국어로 기록한다.
11. branch 요청은 `branch` skill, commit 요청은 `commit` skill, PR 요청은 `pull-request` skill과 `/.agents/templates/PR.md`를 따른다.

작업 완료 후 사용자에게 보내는 최종 응답에는 이번 작업에서 사용한 skill 이름을 포함한다.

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

## 승인 게이트
다음 변경은 high-impact 변경으로 취급한다. 구현 전에 plan-review를 거치고 사용자 승인을 받는다.

- 데이터베이스 스키마 변경
- 의존성 추가
- public API 규격 변경
- 인증 또는 권한 로직 변경
- 인프라 또는 배포 설정 변경
- 여러 모듈에 영향을 주는 큰 리팩터링

일반 작업도 편집 전에 변경 범위와 검증 방법을 짧게 밝힌다.
작은 문서 수정이나 단일 파일 수정은 별도 plan 없이 편집 전 scope 공유로 진행할 수 있다.

## 작업 추적
구현 작업 보고서는 `back/.agents/reports/<task>.md`에 요청 단위의 로그를 남긴다.
같은 작업 단위의 후속 요청은 새 보고서를 만들지 않고 기존 REPORT를 계속 갱신한다.
API를 추가, 변경, 삭제하는 작업은 REPORT에 최종 API 규격을 함께 남긴다.

- `User Request`: 작업에 직접 영향을 준 사용자 요청
- `Agent Interpretation`: 요청을 작업 기준으로 해석한 내용
- `Tool Use Log`: 파일 조회, 검색, 테스트, 빌드, git, 외부 문서 조회의 핵심 요약

Prompt Log에는 사용자 요청, 해석, 도구 사용 결과의 안전한 요약을 한국어로 기록한다. file path, class name, command, API field 같은 식별자는 원문을 유지한다.

## 완료 체크리스트
1. 변경한 영역에 맞는 검증 명령을 실행한다.
2. 변경 목록이 현재 작업 범위의 source와 설정 파일 중심인지 확인한다.
3. 구현 작업은 백엔드 `code-review` skill 기준으로 self-review한다.
4. 구현 작업이면 같은 작업 단위의 REPORT를 갱신한다.
5. 무엇을 변경했고 어떤 검증을 실행했는지 보고한다.
6. 사용자에게 보내는 최종 응답에 사용한 skill 목록을 보고한다.
7. branch 생성 또는 전환이 요청되면 `branch` skill을 따른다.
8. commit이 요청되면 `commit` skill을 따른다.
9. PR이 요청되면 `pull-request` skill과 `/.agents/templates/PR.md`를 따른다.
