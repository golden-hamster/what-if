---
name: commit
description: 구현 후 변경사항을 확인하고 Git commit을 만든다. Codex가 staging, commit 단위 분리, 대량 변경 분해, commit message 작성, 검증 결과 확인, git commit 생성을 요청받았을 때 사용한다.
---

# 커밋 생성

## 목적
의도한 변경만 하나의 논리적 단위로 staging하고, 저장소 규칙에 맞는 한글 commit message로 commit을 만든다.

## 절차
1. `git status --short`로 변경 파일을 확인한다.
2. 저장소의 git repository 상태를 확인하고 commit 가능 여부를 보고한다.
3. 사용자나 다른 도구가 만든 변경을 보존한다.
4. generated output, unrelated 변경, 로컬 agent 산출물이 제외되었는지 확인한다.
5. 변경 파일을 logical unit 후보로 나눈다.
6. 여러 logical unit이 있으면 사용자가 "한 커밋으로"라고 명시하지 않은 한 여러 commit으로 나눈다.
7. 현재 commit에 포함할 파일만 explicit path로 staging한다.
8. `git diff --cached --name-status`로 staged 범위가 단일 logical unit인지 다시 확인한다.
9. 관련 검증 결과를 확인한다.
10. 한글 commit message를 만들 때는 Encoding Guard를 적용한다.
11. 사용자가 요청한 경우에만 `git commit`을 실행한다.
12. commit 후 `git status --short`와 `git log -1 --oneline`으로 결과를 확인한다.

## Commit 단위
- 한 commit에는 하나의 논리적 변경만 담는다.
- commit type은 commit의 실제 변경 성격으로 고른다.
- commit에는 현재 작업과 관련된 변경만 포함한다.
- 사용자가 "현재 변경한 것들 커밋해줘"라고 말해도 logical unit이 여러 개면 여러 commit을 만든다.
- 사용자가 "한 커밋으로"라고 명시하면 한 commit으로 묶을 수 있지만, 리뷰 위험이 크면 먼저 위험을 짧게 알린다.
- logical unit은 변경 이유가 같은지만 보지 말고, 변경 계층과 리소스 경계까지 함께 본다.

## Commit 분리 우선순위
다음 기준을 위에서부터 적용해 commit 후보를 나눈다.

1. agent 문서, skill, rule 변경은 애플리케이션 코드와 분리한다.
2. 의존성 변경은 애플리케이션 코드와 분리한다.
   예: `build.gradle`, `settings.gradle`, dependency lock 파일
3. 런타임 설정 파일 변경은 애플리케이션 코드와 분리한다.
   예: `application.yml`, `logback-spring.xml`, profile 설정 파일
4. DB schema migration은 애플리케이션 코드와 분리한다.
5. 백엔드와 프론트엔드 변경은 분리한다.
6. 공통 인프라 코드와 도메인 비즈니스 로직 변경은 분리한다.
   예: filter, interceptor, aspect, argument resolver 같은 공통 인프라 변경은 `OrderService`, `SimulationService` 같은 도메인 로직 변경과 별도 commit으로 만든다.
   단, 공통 인프라 코드가 별도 등록 설정 없이는 동작하지 않는 경우 해당 인프라 코드와 필수 등록 설정은 같은 commit에 둔다.
7. 같은 계층 안에서도 서로 다른 도메인 리소스는 분리한다.
   예: `simulation` API 변경과 `order` API 변경은 별도 commit으로 만든다.
8. 테스트는 검증하는 production 변경과 같은 commit에 둔다.
   예: `SimulationController` 변경은 `SimulationApiE2ETest`와 함께, `OrderController` 변경은 `OrderApiE2ETest`와 함께 둔다.
9. 한 파일에 여러 리소스 변경이 섞이면 가능한 범위에서 부분 staging으로 나눈다.
   예: `TradingPage`에 simulation 조회 변경과 order command 변경이 함께 있으면 각각의 commit에 필요한 hunk만 stage한다.

## Commit 분리 Gate
staging 전에 다음 질문에 하나라도 해당하면 commit을 나눈다.

- agent 문서, skill, rule 변경과 애플리케이션 코드 또는 테스트 코드가 함께 있는가?
- 백엔드 변경과 프론트엔드 변경이 함께 있는가?
- 의존성 변경과 애플리케이션 코드 또는 테스트 코드가 함께 있는가?
- 런타임 설정 파일 변경과 애플리케이션 코드 또는 테스트 코드가 함께 있는가?
- 공통 인프라 코드와 도메인 비즈니스 로직 변경이 함께 있는가?
- 같은 계층 안에서 simulation, order, account, auth처럼 서로 다른 도메인 리소스 변경이 함께 있는가?
- production code 변경과 단순 coverage 보강 test가 함께 있는가?
- test infrastructure 변경과 실제 test case 대량 추가가 함께 있는가?
- 서로 다른 test layer의 대량 변경이 함께 있는가?
- formatting, rename, refactor가 behavior change 또는 test addition과 함께 있는가?
- CI/CD 또는 배포 변경이 feature/test/docs 변경과 함께 있는가?
- DB schema migration이 애플리케이션 feature, service logic, API 변경과 함께 있는가?
- 삭제 파일이 있고 그 삭제가 현재 logical unit 설명만으로 충분히 설명되지 않는가?

권장 분리 예:

```text
docs: agent 작업 기준 정리
test: 기존 repository coverage 보강
test: E2E 테스트 인프라 추가
feat(db): simulation 사용자 unique 제약 추가 (#123)
feat(simulation): 내 시뮬레이션 조회 API 추가 (#123)
refactor(simulation): 시뮬레이션 API를 id 기준으로 정리 (#123)
refactor(order): 주문 API를 시뮬레이션 하위로 정리 (#123)
refactor(front): 시뮬레이션 화면을 id route로 정리 (#123)
refactor(front): 주문 요청을 시뮬레이션 하위 API로 연결 (#123)
```

함께 둘 수 있는 예:

```text
fix: 삭제 권한 검증 추가
feat(simulation): 내 시뮬레이션 조회 API 추가 (#123)
```

기능 또는 버그 수정을 직접 증명하는 테스트는 같은 commit에 둘 수 있다. 예를 들어 삭제 권한 bug를 재현하는 test와 그 test를 통과시키는 최소 production fix는 같은 commit에 포함할 수 있다.
DB schema 변경은 별도 commit으로 먼저 분리한다. 기능 구현에 필요한 migration이라면 `feat(db): ... (#issue)` 형식을 우선 사용하고, DB 제약 자체를 검증하는 repository 또는 migration test는 같은 DB commit에 포함할 수 있다.

## Staging 원칙
- 기본은 explicit file path를 나열해서 staging한다.
- `git add .` 또는 상위 directory 전체 staging은 변경 범위가 단일 logical unit임을 확인한 경우에만 사용한다.
- 같은 파일 안에 서로 다른 logical unit이 섞였으면 부분 staging을 고려한다.
- staging 후 `git diff --cached --stat`과 `git diff --cached --name-status`를 확인한다.

## Encoding Guard
- 한글 commit title이나 body가 있으면 `git commit -m "한글..."`처럼 shell argument로 직접 넘기지 않는다.
- 한글 commit message는 UTF-8 임시 파일에 작성하고 `git commit -F <message-file>`로 commit한다.
- Windows PowerShell에서는 .NET `UTF8Encoding(false)`로 UTF-8 no BOM 임시 파일을 만든다.

예:

```powershell
$messagePath = Join-Path $env:TEMP "codex-commit-message.txt"
$message = @"
feat(simulation): 턴 기반 진행 API 추가 (#46)

POST /api/simulations/me/advance를 추가해 요청한 count만큼 캔들을 진행한다.
"@
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($messagePath, $message, $utf8NoBom)
git commit -F $messagePath
Remove-Item -LiteralPath $messagePath
```

## Commit Message
- 기본 형식은 `<type>: <summary>`를 사용한다.
- issue 기반 작업의 기본 형식은 `<type>(<scope>): <summary> (#<issue-number>)`를 사용한다.
- `type`은 `feat`, `fix`, `refactor`, `test`, `docs`, `chore`, `ci` 중에서 commit의 실제 변경 성격으로 고른다.
- `scope`는 영향을 받는 기능, 도메인, 모듈을 짧은 영어 소문자로 쓴다.
- `<summary>`는 한글로 짧게 작성하고 마침표 없이 끝낸다.
- commit body가 필요하면 한글로 작성한다.
- `type`, `scope`, issue number, file path, class name, API field, command 같은 식별자는 영어를 유지한다.

예:

```text
test(auth): 로그인 검증 E2E 테스트 추가 (#123)
```

```text
feat(auth): 로그인 요청 필드 검증 추가 (#123)

로그인 요청의 필수 필드를 검증하고 실패 시 기존 예외 응답 형식을 유지한다.
```

## Commit Body 기준
- summary만으로 의도가 충분하면 제목만 사용한다.
- diff만으로 변경 이유가 드러나지 않거나, 여러 파일이 하나의 의사결정으로 묶이면 body를 작성한다.
- API 규격, DB schema, 인증/권한, 인프라, 의존성, 마이그레이션, 롤백 영향이 있으면 body에 이유와 영향 범위를 적는다.
- DB schema 변경 commit에는 migration 목적, 기존 데이터 영향, 애플리케이션 commit과의 관계를 짧게 적는다.

## 보고
commit hash, commit message, 포함한 변경 범위, 실행한 검증을 짧게 보고한다.
