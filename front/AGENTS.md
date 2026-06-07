# AGENTS.md

## 적용 범위
이 문서의 지침은 `front/` 디렉터리와 그 하위 파일에 적용한다.

이 프론트엔드는 Vite, React, TypeScript 기반 SPA다.

더 깊은 디렉터리에 별도의 `AGENTS.md`가 있으면 그 파일의 지침이 이 문서보다 우선한다.

## 작업 전 확인
프론트엔드 작업을 시작하기 전에 요청과 관련된 문맥을 먼저 확인한다.

- `AGENTS.md`
- `front/AGENTS.md`
- `front/package.json`
- `front/vite.config.ts`
- `front/eslint.config.js`
- 관련 코드가 있는 `front/src`
- `/.agents/skills/` 아래의 공통 workflow skill
- `front/.agents/rules/` 아래의 관련 rule

## Agent 문서 구조
공통 Agent 지침은 `/.agents/` 아래에 둔다. 프론트엔드 전용 Agent 문서는 `front/.agents/` 아래에 둔다.

권장 구조는 다음과 같다.

```text
front/
  AGENTS.md
  .agents/
    rules/
    plans/
    reports/
```

작업 보고서, 계획서, PR 본문 같은 산출물을 만들 때는 `/.agents/templates/`를 우선 사용한다. 프론트엔드 작업 산출물은 `front/.agents/plans/`와 `front/.agents/reports/` 아래에 두고 git에 포함하지 않는다.

## AI 개발 워크플로우
기본 작업 흐름은 루트 `AGENTS.md`의 `Agent 작업 흐름`을 따른다.

프론트엔드 작업에서는 추가로 다음을 적용한다.

- React component, routing, data fetching, bundle 영향이 있으면 `vercel-react-best-practices`를 참고한다.
- UI 작업은 `front/.agents/rules/design.md`를 참고하되, Binance 브랜드를 모방하지 않는다.
- 구현 작업 보고와 UI/API 변경 기록은 이 문서의 `작업 추적` 기준을 따른다.

## 표준 명령
PowerShell에서는 `npm` 대신 `npm.cmd`를 사용한다.

```powershell
npm.cmd install
npm.cmd run dev
npm.cmd run lint
npm.cmd run build
npm.cmd run preview
```

루트에서 실행해야 한다면 먼저 `front/`로 이동한다.

```powershell
cd front
npm.cmd run lint
```

## 구현 기준
- 변경은 작고 집중된 범위로 유지한다.
- 현재 작업 범위의 파일만 수정한다.
- 사용자나 다른 도구가 만든 변경은 보존한다.
- 새 dependency는 필요한 경우에만 추가하고, 추가 이유를 보고한다.
- React component는 `src/app`, `src/pages`, `src/shared` 구조를 우선 따른다.
- component는 기본적으로 named export를 사용한다.
- barrel import는 기본으로 만들지 않는다. 필요한 파일에서 직접 import한다.
- API 호출은 `src/shared/api/httpClient.ts`의 `request<T>()`를 우선 사용한다.
- routing은 `src/app/router.tsx`에서 관리한다.
- 서버 상태는 TanStack Query를 우선 사용한다.
- design 작업은 `front/.agents/rules/design.md`를 참고하되, Binance 브랜드를 모방하지 않는다.

## 검증 기준
- 프론트엔드 코드 변경은 변경 범위에 맞게 `npm.cmd run lint`와 `npm.cmd run build`를 우선 실행한다.
- UI 변경은 가능한 경우 dev server를 띄워 브라우저에서 확인한다.
- 백엔드 Gradle 테스트는 프론트엔드만 변경한 경우 실행하지 않는다.

## 작업 추적
구현 작업 보고서는 `front/.agents/reports/<task>.md`에 요청 단위의 로그를 남긴다.
같은 작업 단위의 후속 요청은 새 보고서를 만들지 않고 기존 REPORT를 계속 갱신한다.

API 호출, route, 화면 상태, 주요 UI 변경이 있으면 REPORT에 최종 동작 기준을 함께 남긴다.
