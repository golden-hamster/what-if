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
    reports/
    rules/
```

PR 본문을 만들 때는 `/.agents/templates/PR.md`를 우선 사용한다.

## AI 개발 워크플로우
issue, branch, commit, PR 작업은 루트 `AGENTS.md`의 공통 workflow를 따른다.

구현은 별도 plan/report 산출물 대신 채팅에서 짧은 scope와 검증 방법을 공유하고 진행한다.

- React component, routing, data fetching, bundle 영향이 있으면 `vercel-react-best-practices`를 참고한다.
- UI 작업은 `front/.agents/rules/design.md`를 참고하되, Binance 브랜드를 모방하지 않는다.
- 구현 후 변경 범위에 맞게 lint, build, 브라우저 확인 결과를 보고한다.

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
- 검증용으로 띄운 dev server, mock server는 테스트 후 종료한다. 유지해야 하면 사용자에게 남은 포트와 PID를 보고한다.
- UI 변경 작업 후 스크린샷을 남길 수 있으면 `front/.agents/reports/<issue-slug>/` 아래에 로컬 검증 자료로 저장한다.
- 단일 화면 작업은 `desktop.png`, `mobile.png`를 바로 저장한다.
- 예: `front/.agents/reports/#19-trading-candles/desktop.png`, `front/.agents/reports/#19-trading-candles/mobile.png`
- 여러 화면 작업은 `desktop/`, `mobile/` 디렉터리 아래에 화면 이름으로 저장한다.
- 예: `front/.agents/reports/#21-auth-flow/desktop/auth.png`, `front/.agents/reports/#21-auth-flow/mobile/auth.png`
- 백엔드 Gradle 테스트는 프론트엔드만 변경한 경우 실행하지 않는다.
