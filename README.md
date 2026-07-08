# 그때살걸(What If)

실제 Binance BTCUSDT 과거 캔들 데이터를 기반으로, 날짜 정보를 숨긴 상태에서 레버리지 매매를 진행하는 트레이딩 시뮬레이션 서비스입니다.

사용자는 과거 어느 시점인지 모르는 상태에서 차트와 거래량만 보고 진입, 청산, 종료를 판단합니다. 시뮬레이션 종료 후에는 공개된 시장 구간, 수익률, 거래 통계, AI 리포트를 확인할 수 있습니다.

## 현재 구현 범위

### 인증과 계좌

- 회원가입과 로그인
- Spring Security + JWT 인증
- 회원가입 시 USD 계좌 초기화
- 사용자별 시뮬레이션, 주문, 포지션 접근 권한 검증

### 시뮬레이션

- BTC 기준 랜덤 과거 시작 시각 선택
- 랜덤 시작 시각 하한: 2020-01-01 00:00
- 사용자별 진행 중 시뮬레이션 1개 제한
- 턴 기반 진행
  - 진행 단위: 1개, 5개, 20개, 50개, 100개
  - 진행 기준: 1분봉 캔들
- 진행 중 차트 조회
  - 1m, 5m, 15m, 30m, 1h, 6h, 1d
  - 공개된 시간 범위 안에서만 캔들 조회
- 시뮬레이션 종료
  - 열린 포지션 또는 대기 중인 지정가 주문이 있으면 종료 불가
  - 종료 시 최종 자산, 수익률, 거래 통계 생성
  - AI 리포트 생성을 위한 outbox event 생성

### 거래

- One-way Mode
  - 하나의 시뮬레이션에서 동시에 OPEN 포지션은 하나만 유지
- 시장가 주문
- 지정가 주문
- 지정가 주문 취소
- 포지션 전체 종료
- 포지션 증가, 감소, 반전 처리
- 레버리지
  - 1x, 2x, 5x, 10x, 20x, 50x, 100x
- 강제 청산
  - 시뮬레이션 진행 중 청산가에 도달하면 포지션을 LIQUIDATED 처리

### 통계와 AI 리포트

- 시뮬레이션 통계
  - 거래 수
  - 승리/손실 횟수
  - 롱/숏 횟수
  - 최대 수익 금액
  - 최대 손실 금액
  - 평균 레버리지
  - 평균 보유 시간
  - 청산 횟수
  - 시장 수익률
- AI 리포트
  - OpenAI Responses API 연동
  - 시뮬레이션, 통계, 포지션, 멀티 타임프레임 캔들 context 기반 리포트 생성
  - 시뮬레이션 종료 후 outbox 기반 비동기 처리
  - 수동 재생성 API 제공

### 안정성 보강

- Idempotency-Key 기반 command API 멱등성 처리
  - 시뮬레이션 생성, 진행, 종료
  - 시장가 주문, 지정가 주문, 주문 취소, 포지션 종료
- 시뮬레이션 상태 변경 구간의 동시성 제어
- 계좌 잔액 조건부 UPDATE
- outbox event 기반 AI 리포트 재시도 처리
- JSON 기반 구조화 로그

## 프론트엔드

- React + TypeScript + Vite
- TanStack Query 기반 서버 상태 관리
- lightweight-charts 기반 차트 렌더링
- Playwright E2E 테스트 설정
- 주요 화면
  - 홈
  - 로그인/회원가입
  - 대시보드
  - 시뮬레이션 진입
  - 트레이딩 화면
  - 종료된 시뮬레이션 결과 화면

## 주요 API

### Auth

| Method | Path | 설명 |
| --- | --- | --- |
| POST | `/api/auth/signup` | 회원가입 |
| POST | `/api/auth/login` | 로그인 |

### Simulation

| Method | Path | 설명 |
| --- | --- | --- |
| POST | `/api/simulations` | 시뮬레이션 생성 |
| GET | `/api/simulations/me/active` | 진행 중인 내 시뮬레이션 조회 |
| GET | `/api/simulations/me` | 내 시뮬레이션 기록 목록 조회 |
| GET | `/api/simulations/{simulationId}` | 시뮬레이션 상세 조회 |
| GET | `/api/simulations/{simulationId}/candles` | 진행 중 차트 캔들 조회 |
| GET | `/api/simulations/{simulationId}/candles?timeframe=1m` | 종료된 시뮬레이션의 특정 타임프레임 캔들 조회 |
| GET | `/api/simulations/{simulationId}/trading` | 거래 화면 상태 조회 |
| POST | `/api/simulations/{simulationId}/advance` | 시뮬레이션 진행 |
| POST | `/api/simulations/{simulationId}/finish` | 시뮬레이션 종료 |
| GET | `/api/simulations/{simulationId}/stats` | 시뮬레이션 통계 조회 |
| GET | `/api/simulations/{simulationId}/ai-summary` | AI 리포트 조회 |
| POST | `/api/simulations/{simulationId}/ai-summary/generate` | AI 리포트 수동 생성 |

### Order

| Method | Path | 설명 |
| --- | --- | --- |
| POST | `/api/simulations/{simulationId}/orders/market` | 시장가 주문 |
| POST | `/api/simulations/{simulationId}/orders/limit` | 지정가 주문 |
| POST | `/api/simulations/{simulationId}/orders/{orderId}/cancel` | 지정가 주문 취소 |
| POST | `/api/simulations/{simulationId}/positions/close-all` | 현재 포지션 전체 종료 |

## 기술 스택

### Backend

- Java 17
- Spring Boot 3.5
- Spring Web
- Spring Security
- Spring Data JPA
- Bean Validation
- Flyway
- MySQL 8
- H2 Test DB
- JWT
- Logstash Logback Encoder

### Frontend

- React 19
- TypeScript
- Vite
- React Router
- TanStack Query
- lightweight-charts
- Playwright

## 실행

### MySQL

```powershell
docker run --name whatif-mysql `
  -e MYSQL_ROOT_PASSWORD="password" `
  -e MYSQL_DATABASE=whatif `
  -p 3306:3306 `
  -v whatif_mysql_data:/var/lib/mysql `
  -d mysql:8.0
```

### Backend

```powershell
cd back
$env:DB_USERNAME="root"
$env:DB_PASSWORD="password"
$env:JWT_SECRET_KEY="change-this-secret-key-change-this-secret-key"
$env:OPENAI_API_KEY="sk-..."
.\gradlew.bat bootRun
```

AI 리포트를 사용하지 않을 때는 `OPENAI_API_KEY`를 비워둘 수 있습니다. 이 경우 AI 리포트 생성 요청은 실패할 수 있습니다.

### Frontend

```powershell
cd front
npm install
npm run dev
```

기본 프론트엔드 주소는 `http://localhost:5173`입니다.

## 캔들 데이터 import

Binance Data Vision의 kline zip 파일을 로컬에 내려받은 뒤, 서버 실행 시 import runner를 켤 수 있습니다.

```powershell
$env:CANDLE_IMPORT_ENABLED="true"
$env:CANDLE_IMPORT_DATA_PATH="C:\path\to\BTCUSDT\1m"
```

`CANDLE_IMPORT_DATA_PATH`는 Binance kline zip 파일들이 들어 있는 디렉터리를 가리킵니다. 디렉터리 경로에서 asset symbol, source symbol, timeframe을 해석해 import합니다.

현재 시뮬레이션 진행 기준은 1분봉이며, 차트와 AI context를 위해 다음 timeframe을 함께 사용할 수 있습니다.

- 1m
- 5m
- 15m
- 30m
- 1h
- 6h
- 1d

## 테스트

### Backend

```powershell
cd back
.\gradlew.bat test
```

### Frontend

```powershell
cd front
npm run lint
npm run build
npm run test:e2e
```

## 프로젝트 구조

```text
whatif/
  back/   Spring Boot backend
  front/  React frontend
```
