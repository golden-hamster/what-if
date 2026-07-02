# Coding Style 규칙

## 목적
백엔드 Java/Spring 코드는 읽기 쉽고 테스트 가능한 구조로 작성한다.

## 예시 사용 기준
- 예시는 규칙을 해석하기 위한 대표 패턴이다. 실제 class, method, field 이름은 해당 도메인 용어를 사용한다.
- 긴 구현 예시보다 자주 반복되는 형태와 실수하기 쉬운 경계를 우선 문서화한다.
- 예시가 없는 영역은 이 문서의 책임 분리와 naming 기준을 적용한다.

## 공통 원칙
- 패키지는 `controller`, `service`, `repository`, `entity`, `dto`, `security`, `exception`, `config`, `client`, `event`, `logging` 책임에 맞춰 배치한다.
- 변경은 작고 집중된 범위로 유지한다.
- 현재 작업 범위의 파일만 수정한다.
- 각 method와 class는 하나의 주된 책임을 갖게 한다.
- 깊은 중첩은 guard clause나 private method로 줄인다.
- magic value는 의미 있는 상수나 설정으로 분리한다.
- 출력은 logger로 남긴다.
- abstraction은 중복 제거, 책임 분리, 테스트 가능성 개선이 분명할 때만 만든다.

## Backend Java / Spring
- 기본 패키지는 `com.goldenhamster.whatif`이다.
- `Controller -> Service -> Repository` 흐름을 사용한다.
- Controller는 HTTP 요청/응답 규격과 validation 진입점에 집중한다.
- 비즈니스 로직과 권한 판단은 Service에 둔다.
- Repository는 데이터 접근만 담당한다.
- Spring bean은 `@RequiredArgsConstructor`와 `private final` field로 constructor injection을 사용한다.
- Controller의 데이터 접근은 Service를 통해 수행한다.
- Service는 domain/application 객체와 DTO에 의존한다.
- transaction boundary는 Service layer에 둔다.

## Naming Conventions

### Classes

| 대상 | 패턴 | 예시 |
| --- | --- | --- |
| Entity | `{Name}` 단수형 | `User`, `Simulation` |
| Controller | `{Resource}Controller` | `UserController`, `SimulationController` |
| Service | `{Domain}Service` | `UserService`, `SimulationService` |
| Application Service | `{Domain}ApplicationService` | `SimulationApplicationService` |
| Facade Service | `{Domain}{Action}FacadeService` | `OrderCreateFacadeService` |
| Event Handler | `{Domain}EventHandler` | `SimulationEventHandler` |
| Repository | `{Entity}Repository` | `UserRepository`, `SimulationRepository` |
| Request DTO | `{Resource}{Action}Request` | `UserCreateRequest`, `MarketOrderCreateRequest` |
| Response DTO | `{Resource}{Purpose}Response` | `UserProfileResponse`, `MarketOrderResponse` |
| Page/List Response DTO | `{Resource}PageResponse`, `{Resource}ListResponse` | `UserPageResponse`, `OrderListResponse` |
| Domain Event | `{Domain}{Action}Event` | `SimulationEndedEvent`, `OrderCreatedEvent` |
| Exception | `{Domain}{Reason}Exception` 또는 공통 base exception | `SimulationNotFoundException` |
| Unit Test | `{Class}Test` | `SimulationPlaybackSpeedTest` |
| Service Integration Test | `{Service}IntegrationTest` | `OrderServiceIntegrationTest` |
| Repository Test | `{Repository}Test` | `CandleRepositoryTest` |
| API E2E Test | `{Feature}ApiE2ETest` | `OrderApiE2ETest` |
| Test Fixture | `{Entity}Fixture` | `UserFixture`, `SimulationFixture` |
| Test Helper | `{Entity}{Purpose}Helper` | `SimulationTimeHelper` |

- 기본 service 계층은 `{Domain}Service`를 사용한다.
- `ApplicationService`와 `FacadeService`는 orchestration 책임이 기존 service에서 분리될 때만 도입한다.

### Methods

메서드 이름은 존재 보장 여부, 반환 타입, 부작용 여부가 드러나게 정한다.

| 상황 | 패턴 | 예시 |
| --- | --- | --- |
| Repository 단순 조건 단건 조회 | `findBy...`, `findFirstBy...` | `findByUserId`, `findFirstByStatus` |
| Repository 단순 조건 다건 조회 | `findAllBy...` | `findAllByUserId`, `findAllByIdIn` |
| Repository 존재/개수 확인 | `existsBy...`, `countBy...` | `existsByUsername`, `countByStatus` |
| 없을 수 있는 조회 | `find...` | `findLatestCompletedCandleBefore`, `findRecentCompletedCandlesBefore` |
| 반드시 존재해야 하는 조회 | `get...` 또는 `get...OrThrow` | `getSimulationByUserId`, `getSimulationOrThrow` |
| 생성 use case | `create{Resource}` | `createSimulation`, `createMarketOrder` |
| 도메인 객체 생성 | `create` 또는 의미 있는 factory 이름 | `User.create`, `Position.open` |
| 수정/상태 변경 | `update...`, `change...`, `complete...` | `updateProfile`, `changeSpeed`, `completeTick` |
| 삭제 | `delete...` | `deletePost` |
| 검증 | `validate...` | `validateOwner` |
| boolean 판단 | `is...`, `has...`, `can...`, `should...` | `isRunning`, `hasNextCandle`, `canAdvance` |
| DTO 단일 source 변환 | `from` | `UserResponse.from(user)` |
| DTO 여러 값 조합 | `of` | `MarketOrderResponse.of(order, position)` |
| enum/value 해석 | `of` | `UserRole.of(role)` |

- `Optional<T>`를 반환하는 조회는 `find...`를 우선한다.
- 빈 목록이 정상 결과일 수 있는 조건 검색도 `find...`를 우선한다.
- 다건 repository 조회는 단순 조건이면 `findAllBy...`를 사용하고, 범위/정렬 조건이 섞이면 의도가 드러나는 이름과 `@Query`를 사용한다.
- 조회 대상이 반드시 있어야 하고 없으면 예외로 처리하는 경우는 `get...`을 사용한다.
- 예외 발생 여부를 이름에서 더 드러내야 하는 private helper는 `get...OrThrow`를 사용한다.
- 상태를 바꾸는 method에는 `get`이나 `find`를 사용하지 않는다.
- Entity와 domain 객체 생성에는 `create` 또는 도메인 의미가 드러나는 factory 이름을 사용한다.
- DTO는 단일 source 변환이면 `from`, 여러 값 조합이면 `of`를 사용한다.
- Entity getter, Lombok getter, framework interface 구현 method는 Java 관례에 따라 `get...`을 유지한다.

## Controller
- Controller class는 `@RequiredArgsConstructor`, `@RequestMapping`, `@RestController` 순서로 annotation을 배치한다.
- API endpoint는 `/api/{resources}` 형태를 기본으로 한다.
- resource path는 복수형을 사용한다.
- request body에는 `@Valid @RequestBody`를 사용한다.
- Controller는 request 값을 service에 전달하고 response DTO를 반환하는 orchestration에 머문다.
- Controller response body는 `back/.agents/rules/api-spec.md`의 공통 응답 규격을 따른다.

좋은 예시:

```java
@RequiredArgsConstructor
@RequestMapping("/api/users")
@RestController
public class UserController {

    private final UserService userService;

    @PostMapping
    public ResponseEntity<ApiResponse<UserResponse>> createUser(
            @Valid @RequestBody UserCreateRequest request
    ) {
        UserResponse response = userService.createUser(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.created(response));
    }
}
```

## Service / Transaction
- Service class는 기본적으로 `@Service`, `@RequiredArgsConstructor`, `@Transactional(readOnly = true)`를 사용한다.
- write 동작을 수행하는 method에는 method-level `@Transactional`을 붙인다.
- ownership, permission, existence check는 service layer에서 수행한다.
- DTO 변환은 `Response.from(entity)` 또는 `Response.of(...)` 패턴을 우선 사용한다.

좋은 예시:

```java
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;

    @Transactional
    public UserResponse updateUser(Long userId, UserUpdateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(UserNotFoundException::new);

        user.updateName(request.name());
        return UserResponse.from(user);
    }
}
```

## Repository / Persistence
- Repository는 `JpaRepository<Entity, Long>` 형태를 기본으로 한다.
- method-name query는 조건 1~2개의 단순 equality 조회에 사용한다.
- 중첩 property, 비교/범위 조건, 명시 정렬, `Pageable`, 조건 3개 이상 중 하나라도 있으면 의도가 드러나는 method 이름과 `@Query`를 사용한다.
- repository method 이름은 SQL 조건 나열보다 호출자가 읽는 use case 의미를 우선한다.
- paging, sorting은 service에서 `Pageable`, `PageRequest`, `Sort`로 조립한다.
- JPA relationship, cascade, fetch 전략 변경은 high-impact 가능성이 있으므로 계획과 테스트를 동반한다.

좋은 예시:

```java
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
```

복잡한 query 예시:

```java
public interface CandleRepository extends JpaRepository<Candle, Long> {

    @Query("""
            select c
            from Candle c
            where c.asset.symbol = :assetSymbol
              and c.timeframe = :timeframe
              and c.closeTime < :currentTime
            order by c.openTime desc
            """)
    List<Candle> findRecentCompletedCandlesBefore(
            @Param("assetSymbol") String assetSymbol,
            @Param("timeframe") String timeframe,
            @Param("currentTime") LocalDateTime currentTime,
            Pageable pageable
    );
}
```

## Entity / Domain
- Entity는 `@NoArgsConstructor(access = AccessLevel.PROTECTED)`, `@Getter`, `@Table`, `@Entity` 조합을 우선한다.
- Entity class는 단수형, table name은 명시적인 복수형 snake_case를 사용한다. 예: `User` -> `users`, `OrderItem` -> `order_items`.
- Entity에는 `@Table(name = "...")`로 table name을 명시한다.
- id field는 `Long id`와 `@Id`, `@GeneratedValue(strategy = GenerationType.IDENTITY)`를 우선 사용한다.
- Entity field는 외부에서 직접 변경하지 못하게 둔다.
- 생성은 private constructor와 static factory method를 우선한다.
- 단순 생성은 `create`, 상태나 행위 의미가 있으면 `open`, `marketExecuted`처럼 도메인 의미가 드러나는 이름을 사용한다.
- 상태 변경은 의미 있는 domain method로 표현한다.
- `@ManyToOne`은 `fetch = FetchType.LAZY`를 사용한다.
- 도메인 불변식은 entity factory method, private constructor, update method에서 검증한다.

좋은 예시:

```java
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "users")
@Entity
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String email;

    @Column(nullable = false, length = 50)
    private String name;

    private User(String email, String name) {
        this.email = email;
        this.name = name;
    }

    public static User create(String email, String name) {
        return new User(email, name);
    }

    public void updateName(String name) {
        this.name = name;
    }
}
```

## DTO / Validation
- DTO는 `dto.<domain>` 아래에 두고, request/response DTO만 각각 `request`, `response` 하위 패키지로 분리한다.
- request DTO 이름은 `*Request`, response DTO 이름은 `*Response` suffix를 사용한다.
- request/response DTO는 Java `record`를 사용한다.
- request DTO에는 필요한 Jakarta Validation을 둔다.
- Controller의 request body에는 필요한 경우 `@Valid`를 사용한다.
- response DTO 의미나 필드명 변경은 API 규격 변경으로 보고 `back/.agents/rules/api-spec.md`를 따른다.
- response DTO는 entity를 인자로 받는 `from` 또는 필요한 값들을 받는 `of` factory method를 우선한다.

좋은 예시:

```java
public record UserResponse(
        Long userId,
        String email,
        String name
) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getName()
        );
    }
}
```

## API 문서화 / Swagger
- 백엔드 API 문서화는 Springdoc OpenAPI/Swagger를 우선 고려한다.
- Swagger/OpenAPI 의존성이나 설정 추가는 dependency 또는 infrastructure 변경으로 보고 plan-review와 사용자 승인을 거친다.
- API 문서는 실제 controller, DTO, validation, status code와 일치해야 한다.
- 인증이 필요한 API는 보안 요구사항이 문서에서 드러나야 한다.
- 관리자 API, 내부 API, secret, token, 개인정보가 문서 예시나 description에 노출되지 않게 한다.
- 상세 비즈니스 규칙은 API 문서 주석보다 도메인 문서나 rule 문서에 남긴다.

## Exception Handling
- 대표 예외는 `BadRequestException`, `UnauthorizedException`, `ForbiddenException`, `NotFoundException`, `ConflictException` 계층을 우선 사용한다.
- 도메인 예외는 HTTP status 의미에 맞는 대표 예외를 상속한다.
- `RuntimeException`이나 catch-all `Exception` 기반 흐름을 새로 만들지 않는다.
- 예외 응답 매핑은 공통 exception handler에서 관리한다.
- validation 실패는 DTO validation과 exception handler 흐름으로 처리한다.
- 예외를 추가하면 API error response shape와 테스트 필요 여부를 함께 확인한다.

좋은 예시:

```java
User user = userRepository.findById(userId)
        .orElseThrow(UserNotFoundException::new);
```

## Transaction
- transaction boundary는 Service layer에 둔다.
- class-level `@Transactional(readOnly = true)`와 write method의 method-level `@Transactional`을 조합한다.
- read/write 의도를 method 이름과 annotation으로 명확히 한다.
- JPA dirty checking, lazy loading, cascade 동작에 의존하는 변경은 테스트로 검증한다.
- transaction 또는 persistence 동작이 중요한 변경은 `back/.agents/skills/testing/SKILL.md`에 따라 H2 기반 테스트를 작성한다.

## Logging
- 일반 출력도 logger로 남긴다.
- 요청 추적, 예외, 성능 측정처럼 공통 관심사는 filter, exception handler, aspect에서 처리한다.
- 중요한 비즈니스 이벤트와 운영상 의미 있는 상태 변화는 service 경계에서 `info`로 남긴다.
- 처리된 예외, validation 실패, 인증 실패, 외부 요청 실패는 `warn`으로 남긴다.
- 복구 불가능하거나 조사가 필요한 내부 오류는 `error`로 남긴다.
- Repository 호출, method 실행 시간, 상세 진단 정보는 기본적으로 `debug` 또는 slow log로 제한한다.
- 로그에는 민감 정보 없는 식별자와 상태만 남긴다. 예: `user_id`, `simulation_id`, `order_id`, `position_id`, `status`, `operation`.
- token, password, request/response body 전문, OpenAI prompt/response 전문, 개인정보는 로그에 남기지 않는다.
- 구조화 로그가 필요한 운영 이벤트는 `StructuredArguments.kv(...)`를 사용한다.
- 로그 수집과 검색이 필요한 이벤트는 `event` field를 함께 남긴다. 예: `event=simulation_advanced`.
- 모든 method 진입, DTO 변환, 단순 validation 성공, 반복 loop 내부처럼 상태 변화가 없는 로그는 남기지 않는다.
- 예외는 복구하거나 상위로 전달하고, 운영상 추적이 필요하면 적절한 level로 기록한다.

좋은 예시:

```java
log.info(
        "Simulation advanced",
        kv("event", "simulation_advanced"),
        kv("user_id", userId),
        kv("simulation_id", simulation.getId()),
        kv("requested_count", count),
        kv("advanced_count", candles.size())
);

log.warn(
        "Handled exception",
        kv("status", status.value()),
        kv("exception", exception.getClass().getSimpleName())
);
```

## Formatting
- Java indentation은 4 spaces를 사용한다.
- opening brace는 선언과 같은 줄에 둔다.
- import는 명시적으로 선언한다.
- record component가 2개 이상이면 한 줄에 하나씩 배치한다.
- 필요한 import와 실행되는 코드만 남긴다.
- 수정 대상은 source와 설정 파일로 제한한다.

## 완료 전 체크
- layer boundary를 지켰는가?
- API 규격, security, testing rules와 일치하는가?
- request/response DTO가 record인가?
- Controller가 얇고 Service가 비즈니스 흐름과 권한 판단을 담당하는가?
- Repository가 persistence query만 담당하는가?
- transaction boundary가 Service layer에 있는가?
- 로그 level과 민감 정보 처리 기준을 지켰는가?
- 변경 범위에 맞는 테스트를 작성하거나 갱신했고, 관련 검증 명령을 실행했는가?
- diff는 현재 작업 범위의 source와 설정 변경만 포함하는가?
