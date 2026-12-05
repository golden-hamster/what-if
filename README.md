# 그때살걸 (What If)

실제 Binance BTCUSDT 과거 캔들 데이터를 기반으로, 날짜가 가려진 무작위 시장에서 캔들을 순차적으로 진행하며 거래하는 턴 기반 레버리지 트레이딩 시뮬레이션 서비스입니다. 거래 종료 후 AI 리포트를 통해 자신의 판단과 거래 패턴을 복기할 수 있습니다.

## 서비스 화면

### 거래 시뮬레이션
<img width="2422" height="1212" alt="image" src="https://github.com/user-attachments/assets/ea7928cf-9ef9-4615-a45a-10e23c293434" />

### AI 거래 리포트
<img width="710" height="838" alt="image" src="https://github.com/user-attachments/assets/19a466fb-052a-44df-9664-74878cbe7f43" />


## 기술 스택

### Backend

- Java 17, Spring Boot 3.5
- Spring Data JPA, MySQL 8, Flyway
- Spring Security, JWT
- OpenAI Responses API, Vector Store, File Search

### Frontend

- React 19, TypeScript, Vite
- TanStack Query, React Router
- lightweight-charts

## 핵심 구현 및 성과

### RAG 기반 거래 평가

- 투자 전략과 시장 이벤트를 저장한 OpenAI Vector Store에서 각 거래와 관련된 근거를 검색하고, 거래 내역과 결합해 AI 리포트를 생성합니다.

```mermaid
flowchart LR
    T["거래 내역·시장 데이터"] --> A["OpenAI Responses API"]
    V["Vector Store<br/>투자 전략·시장 이벤트"] -->|File Search| A
    A --> R["AI 리포트"]
```

### Outbox 기반 AI 리포트 비동기 처리 개선

- 시뮬레이션 종료 트랜잭션에서 AI 리포트 생성 요청을 Outbox 이벤트로 함께 저장하고, 장시간 소요되는 OpenAI 호출은 별도 Worker에서 실행합니다.

#### 기존 방식

Spring Scheduler의 주기적 폴링으로 작업을 실행해 정상 작업도 다음 폴링까지 기다려야 했으며, 처리할 작업이 없어도 DB 조회가 반복됐습니다.

```mermaid
flowchart LR
    A["시뮬레이션 종료 요청"] --> T["종료 처리"]
    T --> D["Outbox 이벤트 저장"]
    T --> R["종료 응답"]
    S["Spring Scheduler"] -->|주기적 폴링| D
    D -->|대기 작업 반환| S
    S -->|작업 실행 요청| W["Outbox Worker 실행"]
    W --> O["OpenAI API 호출"]
    O --> P["AI 리포트 저장"]
```

#### 개선 방식

트랜잭션 커밋 후 Spring Event로 작업을 즉시 실행하고, 서버 장애 등으로 처리되지 않은 작업만 저빈도 폴링으로 복구하도록 개선했습니다.

```mermaid
flowchart LR
    A["시뮬레이션 종료 요청"] --> T["종료 처리"]
    T --> D["Outbox 이벤트 저장"]
    T --> R["종료 응답"]
    T -->|커밋 후 Spring Event| W["Outbox Worker 즉시 실행"]
    S["Recovery Scheduler"] -.->|저빈도 폴링| D
    D -.->|미처리 작업 반환| S
    S -.->|복구 작업 실행 요청| W
    W --> O["OpenAI API 호출"]
    O --> P["AI 리포트 저장"]
```

- 재시도 가능한 오류와 최종 실패를 구분하고, 처리 중 중단된 작업을 다시 선점할 수 있도록 복구 흐름을 구성했습니다.

### 명령 요청 멱등성 보장

- `Idempotency-Key` 기반 요청 선점과 완료 응답 재사용으로 중복 클릭 및 네트워크 재시도에 의한 중복 실행을 방지합니다.
- 시뮬레이션 생성·진행·종료와 주문 생성·취소·포지션 종료 등 상태 변경 API에 동일한 멱등 처리 구조를 적용했습니다.

```mermaid
flowchart LR
    A["요청 + Idempotency-Key"] --> B{"처리 이력 존재?"}
    B -->|Yes| C["기존 응답 반환"]
    B -->|No| D["Key 선점"]
    D --> E["명령 실행"]
    E --> F["응답 저장 후 반환"]
```

## 트러블슈팅

### Outbox 재처리 시 오래된 결과 반영 방지

AI 응답이 늦어 작업 시간이 초과되면 다른 Worker가 같은 작업을 다시 처리합니다. 이때 새 Worker의 결과가 먼저 저장되어 사용자가 리포트를 확인한 뒤에도 이전 Worker의 늦은 결과가 반영되면, 리포트 내용이 다른 결과로 덮이거나 완료 상태가 다시 실패로 바뀔 수 있었습니다.

#### 문제 상황

```mermaid
sequenceDiagram
    participant A as 이전 Worker
    participant B as 새 Worker
    participant DB as Database
    participant U as 사용자
    A->>DB: 작업 선점
    Note over A: OpenAI 응답 지연
    B->>DB: 시간 초과된 작업 재선점
    B->>DB: 새 결과 저장
    U->>DB: AI 리포트 조회
    DB-->>U: 새 Worker의 리포트 응답
    A->>DB: 늦게 도착한 결과 저장
    DB-->>A: 저장 허용
    U->>DB: AI 리포트 재조회
    DB-->>U: 내용이 바뀌거나 실패 상태인 리포트
```

#### 개선 후

- Worker가 작업을 가져갈 때마다 이전보다 큰 처리 번호를 발급해 현재 작업의 소유자를 구분했습니다. 이 처리 번호를 Fencing Token으로 사용했습니다.
- DB에 저장된 처리 번호와 Worker가 가진 번호가 일치할 때만 결과를 반영했습니다.
- 이전 처리 번호를 가진 Worker의 늦은 결과는 폐기하고, Outbox 이벤트와 AI 리포트 상태는 하나의 트랜잭션에서 함께 확정했습니다.

```mermaid
sequenceDiagram
    participant A as 이전 Worker · 처리 번호 1
    participant B as 새 Worker · 처리 번호 2
    participant DB as Database
    participant U as 사용자
    A->>DB: 처리 번호 1로 작업 시작
    Note over A: OpenAI 응답 지연
    B->>DB: 시간 초과된 작업 재선점
    B->>DB: 처리 번호 2로 성공 상태 저장
    A->>DB: 늦게 도착한 결과 저장 시도
    DB-->>A: 처리 번호 불일치 · 변경 거부
    Note over A: 오래된 처리 결과 폐기
    U->>DB: AI 리포트 조회
    DB-->>U: 새 Worker의 리포트 유지
```

## 실행 방법

### 1. MySQL 실행

```powershell
docker run --name whatif-mysql `
  -e MYSQL_ROOT_PASSWORD="password" `
  -e MYSQL_DATABASE=whatif `
  -p 3306:3306 `
  -v whatif_mysql_data:/var/lib/mysql `
  -d mysql:8.0
```

### 2. Backend 실행

```powershell
cd back
$env:DB_USERNAME="root"
$env:DB_PASSWORD="password"
$env:JWT_SECRET_KEY="change-this-secret-key-change-this-secret-key"
$env:OPENAI_API_KEY="sk-..."
$env:OPENAI_VECTOR_STORE_IDS="vs_..."
.\gradlew.bat bootRun
```

`OPENAI_VECTOR_STORE_IDS`가 비어 있으면 File Search 없이 AI 리포트를 생성합니다. `OPENAI_API_KEY`가 없으면 AI 리포트 생성 요청은 실패하지만 나머지 시뮬레이션 기능은 사용할 수 있습니다.

### 3. 캔들 데이터 Import

Binance Data Vision에서 kline ZIP 파일을 내려받은 뒤 다음 환경변수를 설정해 서버를 실행합니다.

```powershell
$env:CANDLE_IMPORT_ENABLED="true"
$env:CANDLE_IMPORT_DATA_PATH="C:\path\to\BTCUSDT\1m"
.\gradlew.bat bootRun
```

### 4. Frontend 실행

```powershell
cd front
npm.cmd install
npm.cmd run dev
```

기본 접속 주소는 `http://localhost:5173`입니다.
