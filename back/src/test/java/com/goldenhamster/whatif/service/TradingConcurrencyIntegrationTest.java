package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.dto.order.request.LimitOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.request.MarketOrderCreateRequest;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.account.InsufficientBalanceException;
import com.goldenhamster.whatif.exception.order.InvalidOrderStateException;
import com.goldenhamster.whatif.exception.position.OpenPositionNotFoundException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest
@Tag(TestTags.INTEGRATION)
class TradingConcurrencyIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private SimulationService simulationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PositionRepository positionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanDatabase();
    }

    @Test
    void 동시_시장가_주문은_계좌_잔액을_초과해서_성공하지_않는다() throws Exception {
        User user = createUserWithAccount("concurrency-market-user", "1000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000", "101.00000000", "99.00000000", "100.00000000");
        simulationRepository.save(Simulation.create(user, asset, start.plusMinutes(1), price("1000.00000000")));
        MarketOrderCreateRequest request = new MarketOrderCreateRequest(
                "BUY",
                price("700.00000000"),
                1
        );

        List<RunResult> results = runConcurrently(
                () -> orderService.createMarketOrder(user.getId(), request),
                () -> orderService.createMarketOrder(user.getId(), request)
        );

        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(results).filteredOn(RunResult::isSuccess).hasSize(1);
        assertThat(results).filteredOn(result -> result.isFailureOf(InsufficientBalanceException.class)).hasSize(1);
        assertThat(orderRepository.findAll()).hasSize(1);
        assertThat(positionRepository.findAll()).hasSize(1);
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("300.00000000");
    }

    @Test
    void 서로_다른_진행_요청은_current_time을_순서대로_진행한다() throws Exception {
        User user = createUserWithAccount("concurrency-advance-user", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandles(asset, start, 30);
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, start, price("100000.00000000"))
        );

        List<RunResult> results = runConcurrently(
                () -> simulationService.advanceSimulationByUserId(user.getId(), 5),
                () -> simulationService.advanceSimulationByUserId(user.getId(), 20)
        );

        Simulation reloaded = simulationRepository.findById(simulation.getId()).orElseThrow();
        assertThat(results).allMatch(RunResult::isSuccess);
        assertThat(reloaded.getCurrentTime()).isEqualTo(start.plusMinutes(25));
    }

    @Test
    void 지정가_취소와_턴_진행_체결은_같은_주문을_중복_처리하지_않는다() throws Exception {
        User user = createUserWithAccount("concurrency-limit-user", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000", "100.00000000", "100.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "100.00000000", "101.00000000", "94.00000000", "100.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, start.plusMinutes(1), price("100000.00000000"))
        );
        Long orderId = orderService.createLimitOrder(
                user.getId(),
                new LimitOrderCreateRequest("BUY", price("1000.00000000"), 10, price("95.00000000"))
        ).orderId();

        List<RunResult> results = runConcurrently(
                () -> orderService.cancelLimitOrder(user.getId(), orderId),
                () -> simulationService.advanceSimulationByUserId(user.getId(), 1)
        );

        Order order = orderRepository.findById(orderId).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        List<Position> positions = positionRepository.findAll();
        assertThat(results).filteredOn(RunResult::isSuccess).hasSizeBetween(1, 2);
        assertThat(account.getLockedBalance()).isEqualByComparingTo("0.00000000");
        if (order.getStatus() == OrderStatus.EXECUTED) {
            assertThat(results).filteredOn(result -> result.isFailureOf(InvalidOrderStateException.class)).hasSize(1);
            assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
            assertThat(positions).hasSize(1);
            assertThat(positions.get(0).getStatus()).isEqualTo(PositionStatus.OPEN);
            assertThat(positions.get(0).getSimulation().getId()).isEqualTo(simulation.getId());
        } else {
            assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(account.getAvailableBalance()).isEqualByComparingTo("100000.00000000");
            assertThat(positions).isEmpty();
        }
    }

    @Test
    void 포지션_전체_종료와_청산은_같은_포지션을_중복_처리하지_않는다() throws Exception {
        User user = createUserWithAccount("concurrency-close-liquidation-user", "100000.00000000");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000", "100.00000000", "100.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "100.00000000", "101.00000000", "89.00000000", "95.00000000");
        Simulation simulation = simulationRepository.save(
                Simulation.create(user, asset, start.plusMinutes(1), price("100000.00000000"))
        );
        Long positionId = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10)
        ).positionId();

        List<RunResult> results = runConcurrently(
                () -> orderService.closeAllPosition(user.getId()),
                () -> simulationService.advanceSimulationByUserId(user.getId(), 1)
        );

        Position position = positionRepository.findById(positionId).orElseThrow();
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(results).filteredOn(RunResult::isSuccess).hasSizeBetween(1, 2);
        assertThat(positionRepository.findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)).isEmpty();
        assertThat(position.getStatus()).isIn(PositionStatus.CLOSED, PositionStatus.LIQUIDATED);
        if (position.getStatus() == PositionStatus.CLOSED) {
            assertThat(account.getAvailableBalance()).isEqualByComparingTo("100000.00000000");
        } else {
            assertThat(results).filteredOn(result -> result.isFailureOf(OpenPositionNotFoundException.class)).hasSize(1);
            assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        }
    }

    @SafeVarargs
    private List<RunResult> runConcurrently(Callable<?>... tasks) throws Exception {
        ExecutorService executorService = Executors.newFixedThreadPool(tasks.length);
        CountDownLatch ready = new CountDownLatch(tasks.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<RunResult>> futures = List.of(tasks).stream()
                    .map(task -> executorService.submit(() -> {
                        ready.countDown();
                        start.await();
                        try {
                            task.call();
                            return RunResult.success();
                        } catch (Throwable throwable) {
                            return RunResult.failure(throwable);
                        }
                    }))
                    .toList();

            ready.await();
            start.countDown();
            return futures.stream()
                    .map(this::getResult)
                    .toList();
        } finally {
            executorService.shutdownNow();
        }
    }

    private RunResult getResult(Future<RunResult> future) {
        try {
            return future.get();
        } catch (Exception exception) {
            throw new IllegalStateException("동시성 테스트 결과를 가져오지 못했습니다.", exception);
        }
    }

    private User createUserWithAccount(String username, String balance) {
        User user = userRepository.save(User.create(username, "password", "이삭"));
        accountRepository.save(Account.createInitial(user, price(balance)));
        return user;
    }

    private void saveCandles(Asset asset, LocalDateTime start, int count) {
        for (int index = 0; index < count; index++) {
            saveCandle(
                    asset,
                    start.plusMinutes(index),
                    String.valueOf(100 + index),
                    String.valueOf(101 + index),
                    String.valueOf(99 + index),
                    String.valueOf(100 + index)
            );
        }
    }

    private void saveCandle(
            Asset asset,
            LocalDateTime openTime,
            String openPrice,
            String highPrice,
            String lowPrice,
            String closePrice
    ) {
        candleRepository.save(Candle.create(
                asset,
                "1m",
                openTime,
                openTime.plusSeconds(59),
                price(openPrice),
                price(highPrice),
                price(lowPrice),
                price(closePrice),
                price("10.00000000"),
                price("1000.00000000")
        ));
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");
        jdbcTemplate.execute("TRUNCATE TABLE outbox_events");
        jdbcTemplate.execute("TRUNCATE TABLE position_executions");
        jdbcTemplate.execute("TRUNCATE TABLE ai_reports");
        jdbcTemplate.execute("TRUNCATE TABLE simulation_stats");
        jdbcTemplate.execute("TRUNCATE TABLE positions");
        jdbcTemplate.execute("TRUNCATE TABLE orders");
        jdbcTemplate.execute("TRUNCATE TABLE candles");
        jdbcTemplate.execute("TRUNCATE TABLE simulations");
        jdbcTemplate.execute("TRUNCATE TABLE accounts");
        jdbcTemplate.execute("TRUNCATE TABLE assets");
        jdbcTemplate.execute("TRUNCATE TABLE users");
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }

    private record RunResult(Throwable throwable) {

        static RunResult success() {
            return new RunResult(null);
        }

        static RunResult failure(Throwable throwable) {
            return new RunResult(throwable);
        }

        boolean isSuccess() {
            return throwable == null;
        }

        boolean isFailureOf(Class<? extends Throwable> type) {
            return throwable != null && type.isAssignableFrom(throwable.getClass());
        }
    }
}
