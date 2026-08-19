package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.order.request.LimitOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.request.MarketOrderCreateRequest;
import com.goldenhamster.whatif.dto.simulation.response.SimulationAdvanceResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationCandlePageResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationCandleResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationDetailResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationFinishResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationHistoryCandlesResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationListResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionExecutionAction;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.asset.AssetNotFoundException;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.candle.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.simulation.SimulationAlreadyExistsException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.exception.simulation.SimulationOpenPositionExistsException;
import com.goldenhamster.whatif.exception.simulation.SimulationPendingOrderExistsException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.PositionExecutionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import jakarta.persistence.EntityManager;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
@Tag(TestTags.INTEGRATION)
class SimulationServiceIntegrationTest {

    @Autowired
    private SimulationService simulationService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private PositionRepository positionRepository;

    @Autowired
    private PositionExecutionRepository positionExecutionRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void BTC_1분봉_범위에서_simulation을_생성한다() {
        User user = createUserWithAccount("user1");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        saveCandle(asset, start.plusMinutes(10));

        SimulationResponse response = simulationService.createSimulation(user.getId());

        Simulation simulation = simulationRepository.findById(response.simulationId()).orElseThrow();
        assertThat(simulation.getUser().getId()).isEqualTo(user.getId());
        assertThat(simulation.getAsset().getSymbol()).isEqualTo("BTC");
        assertThat(simulation.getStartTime()).isBetween(start.plusMinutes(1), start.plusMinutes(10));
        assertThat(simulation.getCurrentTime()).isEqualTo(simulation.getStartTime());
        assertThat(simulation.getStatus()).isEqualTo(SimulationStatus.ACTIVE);
        assertThat(simulation.getInitialAsset()).isEqualByComparingTo("100000.00000000");
        assertThat(response.assetSymbol()).isEqualTo("BTC");
        assertThat(response.status()).isEqualTo(SimulationStatus.ACTIVE);
        assertThat(response.initialAsset()).isEqualByComparingTo("100000.00000000");
    }

    @Test
    void BTC_1분봉_candle이_2020년_이전부터_있어도_2020년_이후에서_simulation을_생성한다() {
        User user = createUserWithAccount("user11");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime minimumStartTime = LocalDateTime.of(2020, 1, 1, 0, 0);
        saveCandle(asset, LocalDateTime.of(2019, 1, 1, 0, 0));
        saveCandle(asset, LocalDateTime.of(2019, 12, 31, 23, 0));
        saveCandle(asset, minimumStartTime);

        SimulationResponse response = simulationService.createSimulation(user.getId());

        Simulation simulation = simulationRepository.findById(response.simulationId()).orElseThrow();
        assertThat(simulation.getStartTime()).isAfterOrEqualTo(minimumStartTime);
    }

    @Test
    void 내_active_simulation을_조회한다() {
        User user = createUserWithAccount("user4");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);

        SimulationResponse created = simulationService.createSimulation(user.getId());

        SimulationResponse response = simulationService.getActiveSimulationByUserId(user.getId());

        assertThat(response.simulationId()).isEqualTo(created.simulationId());
        assertThat(response.assetSymbol()).isEqualTo("BTC");
        assertThat(response.status()).isEqualTo(SimulationStatus.ACTIVE);
        assertThat(response.initialAsset()).isEqualByComparingTo("100000.00000000");
    }

    @Test
    void 내_active_simulation이_없으면_조회에_실패한다() {
        User user = createUserWithAccount("user5");

        assertThatThrownBy(() -> simulationService.getActiveSimulationByUserId(user.getId()))
                .isInstanceOf(SimulationNotFoundException.class)
                .hasMessage("진행 중인 시뮬레이션이 없습니다.");
    }

    @Test
    void 같은_사용자는_simulation을_두_번_생성할_수_없다() {
        User user = createUserWithAccount("user6");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);

        simulationService.createSimulation(user.getId());

        assertThatThrownBy(() -> simulationService.createSimulation(user.getId()))
                .isInstanceOf(SimulationAlreadyExistsException.class)
                .hasMessage("이미 생성된 시뮬레이션이 있습니다.");
    }

    @Test
    void 종료된_simulation이_있어도_새_active_simulation을_생성할_수_있다() {
        User user = createUserWithAccount("user-closed-new-active");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        saveCandle(asset, start.plusMinutes(1));

        SimulationResponse closedTarget = simulationService.createSimulation(user.getId());
        simulationService.finishSimulationByUserId(user.getId());

        SimulationResponse active = simulationService.createSimulation(user.getId());

        assertThat(active.simulationId()).isNotEqualTo(closedTarget.simulationId());
        assertThat(simulationRepository.findSimulationsByUserId(user.getId())).hasSize(2);
        assertThat(simulationRepository.existsByUserIdAndStatus(user.getId(), SimulationStatus.ACTIVE)).isTrue();
    }

    @Test
    void 내_simulation_기록_목록은_active와_closed_이력을_함께_응답한다() {
        User user = createUserWithAccount("user-simulation-list");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        saveCandle(asset, start.plusMinutes(1));

        SimulationResponse closedTarget = simulationService.createSimulation(user.getId());
        simulationService.finishSimulationByUserId(user.getId());
        SimulationResponse active = simulationService.createSimulation(user.getId());

        SimulationListResponse response = simulationService.findSimulationsByUserId(user.getId());

        assertThat(response.simulations()).hasSize(2);
        assertThat(response.simulations().get(0).simulationId()).isEqualTo(active.simulationId());
        assertThat(response.simulations().get(0).status()).isEqualTo(SimulationStatus.ACTIVE);
        assertThat(response.simulations().get(0).stats()).isNull();
        assertThat(response.simulations().get(1).simulationId()).isEqualTo(closedTarget.simulationId());
        assertThat(response.simulations().get(1).status()).isEqualTo(SimulationStatus.CLOSED);
        assertThat(response.simulations().get(1).stats()).isNotNull();
        assertThat(response.simulations().get(1).stats().tradeCount()).isZero();
    }

    @Test
    void 종료된_simulation_상세는_결과와_통계와_주문_포지션_기록을_응답한다() {
        User user = createUserWithAccount("user-simulation-detail");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "110.00000000");
        simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                price("100000.00000000")
        ));
        orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10)
        );
        orderService.closeAllPosition(user.getId());
        SimulationFinishResponse finished = simulationService.finishSimulationByUserId(user.getId());

        SimulationDetailResponse response = simulationService.getSimulationById(user.getId(), finished.simulationId());

        assertThat(response.simulation().simulationId()).isEqualTo(finished.simulationId());
        assertThat(response.simulation().status()).isEqualTo(SimulationStatus.CLOSED);
        assertThat(response.simulation().startTime()).isNotNull();
        assertThat(response.simulation().endTime()).isNotNull();
        assertThat(response.stats()).isNotNull();
        assertThat(response.orders()).hasSize(2);
        assertThat(response.positions()).hasSize(1);
        assertThat(response.positions().get(0).status()).isEqualTo(PositionStatus.CLOSED);
    }

    @Test
    void 다른_사용자의_simulation_상세는_조회할_수_없다() {
        User owner = createUserWithAccount("user-simulation-owner");
        User other = createUserWithAccount("user-simulation-other");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        Simulation simulation = simulationRepository.save(Simulation.create(
                owner,
                asset,
                start,
                price("100000.00000000")
        ));

        assertThatThrownBy(() -> simulationService.getSimulationById(other.getId(), simulation.getId()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("시뮬레이션에 접근할 권한이 없습니다.");
    }

    @Test
    void 종료된_simulation의_캔들_기록은_실제_시간을_포함해_조회한다() {
        User user = createUserWithAccount("user-history-candles");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100");
        saveCandle(asset, start.plusMinutes(1), "101");
        saveCandle(asset, start.plusMinutes(2), "102");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                price("100000.00000000")
        ));
        simulation.changeCurrentTime(start.plusMinutes(3));
        simulationService.finishSimulationByUserId(user.getId());

        SimulationHistoryCandlesResponse response = simulationService.getSimulationCandlesById(
                user.getId(),
                simulation.getId(),
                "1m"
        );

        assertThat(response.timeframe()).isEqualTo("1m");
        assertThat(response.candles()).hasSize(3);
        assertThat(response.candles().get(0).openTime()).isEqualTo(start);
        assertThat(response.candles().get(0).closeTime()).isEqualTo(start.plusSeconds(59));
    }

    @Test
    void 종료된_simulation_캔들_기록은_요청한_timeframe으로_조회한다() {
        User user = createUserWithAccount("user-history-candles-5m");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, "1m", start, "10");
        saveCandle(asset, "5m", start, "100");
        saveCandle(asset, "5m", start.plusMinutes(5), "105");
        saveCandle(asset, "5m", start.plusMinutes(10), "110");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                price("100000.00000000")
        ));
        simulation.changeCurrentTime(start.plusMinutes(15));
        simulationService.finishSimulationByUserId(user.getId());

        SimulationHistoryCandlesResponse response = simulationService.getSimulationCandlesById(
                user.getId(),
                simulation.getId(),
                "5m"
        );

        assertThat(response.timeframe()).isEqualTo("5m");
        assertThat(response.candles()).hasSize(3);
        assertThat(response.candles()).extracting("openTime")
                .containsExactly(start, start.plusMinutes(5), start.plusMinutes(10));
        assertThat(response.candles()).extracting("openPrice")
                .containsExactly(price("100"), price("105"), price("110"));
    }

    @Test
    void active_simulation의_전체_캔들_기록은_조회할_수_없다() {
        User user = createUserWithAccount("user-active-history-blocked");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                price("100000.00000000")
        ));

        assertThatThrownBy(() -> simulationService.getSimulationCandlesById(user.getId(), simulation.getId(), "1m"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("종료된 시뮬레이션만 차트 기록을 조회할 수 있습니다.");
    }

    @Test
    void active_simulation_캔들_조회는_최근_페이지부터_초기_참고_캔들까지_커서로_복구한다() {
        User user = createUserWithAccount("user7");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        for (int i = 0; i < 110; i++) {
            saveCandle(asset, start.minusMinutes(110L - i), String.valueOf(1000 + i));
        }
        for (int i = 0; i < 5; i++) {
            saveCandle(asset, start.plusMinutes(i), String.valueOf(2000 + i));
        }
        saveCandle(asset, start.plusMinutes(5), "9999");
        saveCandle(asset, "5m", start, "5000");
        saveCandle(asset, "5m", start.plusMinutes(5), "5005");
        Simulation simulation = Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        );
        simulation.changeCurrentTime(start.plusMinutes(5));
        simulationRepository.save(simulation);

        SimulationCandlePageResponse latestPage = simulationService.getSimulationCandlePageById(
                user.getId(),
                simulation.getId(),
                null,
                50
        );
        SimulationCandlePageResponse middlePage = simulationService.getSimulationCandlePageById(
                user.getId(),
                simulation.getId(),
                latestPage.nextCursor(),
                50
        );
        SimulationCandlePageResponse oldestPage = simulationService.getSimulationCandlePageById(
                user.getId(),
                simulation.getId(),
                middlePage.nextCursor(),
                50
        );
        List<SimulationCandleResponse> allCandles = new ArrayList<>();
        allCandles.addAll(oldestPage.candlesByTimeframe().get("1m"));
        allCandles.addAll(middlePage.candlesByTimeframe().get("1m"));
        allCandles.addAll(latestPage.candlesByTimeframe().get("1m"));

        assertThat(latestPage.candlesByTimeframe().keySet())
                .containsExactly("1m", "5m", "15m", "30m", "1h", "6h", "1d");
        assertThat(latestPage.candlesByTimeframe().get("1m")).hasSize(50);
        assertThat(middlePage.candlesByTimeframe().get("1m")).hasSize(50);
        assertThat(oldestPage.candlesByTimeframe().get("1m")).hasSize(5);
        assertThat(latestPage.hasMore()).isTrue();
        assertThat(middlePage.hasMore()).isTrue();
        assertThat(oldestPage.hasMore()).isFalse();
        assertThat(oldestPage.nextCursor()).isNull();
        assertThat(allCandles).hasSize(105);
        assertThat(allCandles).extracting("startSequence").doesNotHaveDuplicates();
        assertThat(allCandles).extracting("openPrice")
                .startsWith(price("1010"))
                .endsWith(price("2000"), price("2001"), price("2002"), price("2003"), price("2004"))
                .doesNotContain(price("9999"));
        assertThat(latestPage.candlesByTimeframe().get("5m")).hasSize(1);
        assertThat(latestPage.candlesByTimeframe().get("5m")).extracting("openPrice")
                .containsExactly(price("5000"));
    }

    @Test
    void active_simulation_캔들_페이지_크기는_1개부터_1000개까지만_허용한다() {
        User user = createUserWithAccount("user-candle-page-limit");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                price("100000.00000000")
        ));

        assertThatThrownBy(() -> simulationService.getSimulationCandlePageById(
                user.getId(),
                simulation.getId(),
                null,
                0
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("캔들 페이지 크기는 1 이상 1000 이하여야 합니다.");
        assertThatThrownBy(() -> simulationService.getSimulationCandlePageById(
                user.getId(),
                simulation.getId(),
                null,
                1_001
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("캔들 페이지 크기는 1 이상 1000 이하여야 합니다.");
    }

    @Test
    void 내_simulation의_공개_시간_범위_안에서_여러_timeframe_candle을_함께_조회한다() {
        User user = createUserWithAccount("user-candles-5m");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, "1m", start, "10");
        saveCandle(asset, "1m", start.plusMinutes(1), "11");
        saveCandle(asset, "1m", start.plusMinutes(2), "12");
        saveCandle(asset, "1m", start.plusMinutes(3), "13");
        saveCandle(asset, "1m", start.plusMinutes(4), "14");
        saveCandle(asset, "1m", start.plusMinutes(5), "15");
        saveCandle(asset, "1m", start.plusMinutes(6), "16");
        saveCandle(asset, "1m", start.plusMinutes(7), "17");
        saveCandle(asset, "1m", start.plusMinutes(8), "18");
        saveCandle(asset, "1m", start.plusMinutes(9), "19");
        saveCandle(asset, "1m", start.plusMinutes(10), "20");
        saveCandle(asset, "1m", start.plusMinutes(11), "21");
        saveCandle(asset, "1m", start.plusMinutes(12), "22");
        saveCandle(asset, "1m", start.plusMinutes(13), "23");
        saveCandle(asset, "1m", start.plusMinutes(14), "24");
        saveCandle(asset, "5m", start, "100");
        saveCandle(asset, "5m", start.plusMinutes(5), "105");
        saveCandle(asset, "5m", start.plusMinutes(10), "110");
        saveCandle(asset, "5m", start.plusMinutes(15), "115");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(15),
                new BigDecimal("100000.00000000")
        ));

        SimulationCandlePageResponse response = simulationService.getSimulationCandlePageById(
                user.getId(),
                simulation.getId(),
                null,
                null
        );
        List<SimulationCandleResponse> oneMinuteCandles = response.candlesByTimeframe().get("1m");
        List<SimulationCandleResponse> fiveMinuteCandles = response.candlesByTimeframe().get("5m");

        assertThat(oneMinuteCandles).hasSize(15);
        assertThat(fiveMinuteCandles).hasSize(3);
        assertThat(fiveMinuteCandles).extracting("sequence")
                .containsExactly(1, 2, 3);
        assertThat(fiveMinuteCandles).extracting("openPrice")
                .containsExactly(price("100"), price("105"), price("110"));
        assertThat(fiveMinuteCandles).extracting("openPrice")
                .doesNotContain(price("115"));
    }

    @Test
    void 상위_timeframe_candle이_공개_시간_범위와_겹치고_완성되었으면_함께_조회한다() {
        User user = createUserWithAccount("user-candles-1d-overlap");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime dayStart = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime visibleStart = LocalDateTime.of(2021, 1, 1, 22, 20);
        for (int i = 0; i < 100; i++) {
            saveCandle(asset, "1m", visibleStart.plusMinutes(i), String.valueOf(100 + i));
        }
        saveCandle(asset, "1d", dayStart, "1000");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 2, 0, 0),
                new BigDecimal("100000.00000000")
        ));

        SimulationCandlePageResponse response = simulationService.getSimulationCandlePageById(
                user.getId(),
                simulation.getId(),
                null,
                null
        );
        List<SimulationCandleResponse> oneDayCandles = response.candlesByTimeframe().get("1d");

        assertThat(response.candlesByTimeframe().get("1m")).hasSize(100);
        assertThat(oneDayCandles).hasSize(1);
        assertThat(oneDayCandles).extracting("openPrice")
                .containsExactly(price("1000"));
    }

    @Test
    void simulation을_요청한_candle_개수만큼_진행한다() {
        User user = createUserWithAccount("user12");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100");
        saveCandle(asset, start.plusMinutes(1), "101");
        saveCandle(asset, start.plusMinutes(2), "102");
        saveCandle(asset, start.plusMinutes(3), "103");
        saveCandle(asset, start.plusMinutes(4), "104");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 5);
        List<SimulationCandleResponse> oneMinuteCandles = response.candlesByTimeframe().get("1m");

        assertThat(simulation.getCurrentTime()).isEqualTo(start.plusMinutes(5));
        assertThat(response.candlesByTimeframe().keySet())
                .containsExactly("1m", "5m", "15m", "30m", "1h", "6h", "1d");
        assertThat(oneMinuteCandles).hasSize(5);
        assertThat(oneMinuteCandles).extracting("sequence")
                .containsExactly(1, 2, 3, 4, 5);
        assertThat(oneMinuteCandles).extracting("startSequence")
                .containsExactly(1L, 2L, 3L, 4L, 5L);
        assertThat(oneMinuteCandles).extracting("endSequence")
                .containsExactly(1L, 2L, 3L, 4L, 5L);
        assertThat(oneMinuteCandles).extracting("openPrice")
                .containsExactly(price("100"), price("101"), price("102"), price("103"), price("104"));
        assertThat(response.trading().position()).isNull();
    }

    @Test
    void 지원하지_않는_진행_단위이면_simulation_진행에_실패한다() {
        User user = createUserWithAccount("user13");

        assertThatThrownBy(() -> simulationService.advanceSimulationByUserId(user.getId(), 2))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("지원하지 않는 진행 단위입니다.");
    }

    @Test
    void 진행할_candle이_없으면_simulation_진행에_실패한다() {
        User user = createUserWithAccount("user14");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                new BigDecimal("100000.00000000")
        ));

        assertThatThrownBy(() -> simulationService.advanceSimulationByUserId(user.getId(), 1))
                .isInstanceOf(CandleDataNotFoundException.class)
                .hasMessage("진행할 캔들 데이터가 없습니다.");
    }

    @Test
    void LONG_position은_candle_low가_청산가에_닿으면_청산된다() {
        User user = createUserWithAccount("user15");
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100", "105", "89", "95");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));
        account.withdrawAvailableBalance(price("1000.00000000"));
        Position position = positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                PositionSide.LONG,
                price("100.00000000"),
                price("100.00000000"),
                10,
                price("1000.00000000"),
                start
        ));

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 1);

        assertThat(position.getStatus()).isEqualTo(PositionStatus.LIQUIDATED);
        assertThat(position.getExitPrice()).isEqualByComparingTo("90.00000000");
        assertThat(position.getRealizedPnl()).isEqualByComparingTo("-1000.00000000");
        assertThat(position.getProfitRate()).isEqualByComparingTo("-100.0000");
        assertThat(position.getClosedAt()).isEqualTo(start.plusMinutes(1));
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        assertThat(response.trading().position()).isNull();
    }

    @Test
    void SHORT_position은_candle_high가_청산가에_닿으면_청산된다() {
        User user = createUserWithAccount("user16");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100", "111", "95", "105");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));
        Position position = positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                PositionSide.SHORT,
                price("100.00000000"),
                price("100.00000000"),
                10,
                price("1000.00000000"),
                start
        ));

        simulationService.advanceSimulationByUserId(user.getId(), 1);

        assertThat(position.getStatus()).isEqualTo(PositionStatus.LIQUIDATED);
        assertThat(position.getExitPrice()).isEqualByComparingTo("110.00000000");
        assertThat(position.getRealizedPnl()).isEqualByComparingTo("-1000.00000000");
        assertThat(position.getClosedAt()).isEqualTo(start.plusMinutes(1));
    }

    @Test
    void 열린_position이_없으면_simulation을_종료하고_최종_자산을_확정한다() {
        User user = createUserWithAccount("user17");
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime endTime = start.plusMinutes(10);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));
        simulation.changeCurrentTime(endTime);
        account.depositAvailableBalance(price("500.00000000"));

        LocalDateTime beforeFinish = LocalDateTime.now().minusSeconds(1);
        SimulationFinishResponse response = simulationService.finishSimulationByUserId(user.getId());
        LocalDateTime afterFinish = LocalDateTime.now().plusSeconds(1);

        assertThat(simulation.getStatus()).isEqualTo(SimulationStatus.CLOSED);
        assertThat(simulation.getEndTime()).isEqualTo(endTime);
        assertThat(simulation.getFinalAsset()).isEqualByComparingTo("100500.00000000");
        assertThat(simulation.getProfitRate()).isEqualByComparingTo("0.5000");
        assertThat(simulation.getClosedAt()).isBetween(beforeFinish, afterFinish);
        assertThat(response.simulationId()).isEqualTo(simulation.getId());
        assertThat(response.assetSymbol()).isEqualTo("BTC");
        assertThat(response.status()).isEqualTo(SimulationStatus.CLOSED);
        assertThat(response.startTime()).isEqualTo(start);
        assertThat(response.endTime()).isEqualTo(endTime);
        assertThat(response.initialAsset()).isEqualByComparingTo("100000.00000000");
        assertThat(response.finalAsset()).isEqualByComparingTo("100500.00000000");
        assertThat(response.profitRate()).isEqualByComparingTo("0.5000");
        assertThat(response.closedAt()).isBetween(beforeFinish, afterFinish);
    }

    @Test
    void 열린_position이_있으면_simulation을_종료할_수_없다() {
        User user = createUserWithAccount("user18");
        Account account = accountRepository.findByUserId(user.getId()).orElseThrow();
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));
        account.withdrawAvailableBalance(price("1000.00000000"));
        positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                PositionSide.LONG,
                price("100.00000000"),
                price("100.00000000"),
                10,
                price("1000.00000000"),
                start
        ));

        assertThatThrownBy(() -> simulationService.finishSimulationByUserId(user.getId()))
                .isInstanceOf(SimulationOpenPositionExistsException.class)
                .hasMessage("열린 포지션이 있어 시뮬레이션을 종료할 수 없습니다.");
    }

    @Test
    void 이미_종료된_simulation은_다시_종료할_수_없다() {
        User user = createUserWithAccount("user19");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));

        simulationService.finishSimulationByUserId(user.getId());

        assertThatThrownBy(() -> simulationService.finishSimulationByUserId(user.getId()))
                .isInstanceOf(SimulationNotFoundException.class)
                .hasMessage("진행 중인 시뮬레이션이 없습니다.");
    }

    @Test
    void 종료된_simulation은_진행할_수_없다() {
        User user = createUserWithAccount("user20");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100");
        simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        ));
        simulationService.finishSimulationByUserId(user.getId());

        assertThatThrownBy(() -> simulationService.advanceSimulationByUserId(user.getId(), 1))
                .isInstanceOf(SimulationNotFoundException.class)
                .hasMessage("진행 중인 시뮬레이션이 없습니다.");
    }

    @Test
    void BTC_asset이_없으면_simulation을_생성하지_않는다() {
        User user = createUserWithAccount("user2");

        assertThatThrownBy(() -> simulationService.createSimulation(user.getId()))
                .isInstanceOf(AssetNotFoundException.class)
                .hasMessage("자산을 찾을 수 없습니다.");
    }

    @Test
    void BTC_1분봉_candle이_없으면_simulation을_생성하지_않는다() {
        User user = createUserWithAccount("user3");
        assetRepository.save(Asset.create("BTC", "Bitcoin"));

        assertThatThrownBy(() -> simulationService.createSimulation(user.getId()))
                .isInstanceOf(CandleDataNotFoundException.class)
                .hasMessage("BTC 1m 캔들 데이터가 없습니다.");
    }

    @Test
    void 시장가_LONG_포지션은_advance_중_청산되면_현재_포지션에서_제외된다() {
        User user = createUserWithAccount("user-liquidation-order-long");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000", "100.00000000", "100.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "100.00000000", "101.00000000", "89.00000000", "95.00000000");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                price("100000.00000000")
        ));
        Long positionId = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10)
        ).positionId();

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 1);

        Position position = positionRepository.findById(positionId).orElseThrow();
        assertThat(position.getStatus()).isEqualTo(PositionStatus.LIQUIDATED);
        assertThat(position.getExitPrice()).isEqualByComparingTo("90.00000000");
        assertThat(position.getRealizedPnl()).isEqualByComparingTo("-1000.00000000");
        assertThat(position.getProfitRate()).isEqualByComparingTo("-100.0000");
        assertThat(position.getClosedAt()).isEqualTo(start.plusMinutes(2));
        assertThat(simulation.getCurrentTime()).isEqualTo(start.plusMinutes(2));
        Account account = reloadAccount(user);
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        assertThat(positionRepository.findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)).isEmpty();
        assertThat(response.trading().position()).isNull();
    }

    @Test
    void 시장가_SHORT_포지션은_advance_중_청산되면_현재_포지션에서_제외된다() {
        User user = createUserWithAccount("user-liquidation-order-short");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000", "100.00000000", "100.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "100.00000000", "111.00000000", "95.00000000", "105.00000000");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                price("100000.00000000")
        ));
        Long positionId = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("SELL", price("1000.00000000"), 10)
        ).positionId();

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 1);

        Position position = positionRepository.findById(positionId).orElseThrow();
        assertThat(position.getStatus()).isEqualTo(PositionStatus.LIQUIDATED);
        assertThat(position.getExitPrice()).isEqualByComparingTo("110.00000000");
        assertThat(position.getRealizedPnl()).isEqualByComparingTo("-1000.00000000");
        assertThat(position.getProfitRate()).isEqualByComparingTo("-100.0000");
        assertThat(position.getClosedAt()).isEqualTo(start.plusMinutes(2));
        assertThat(simulation.getCurrentTime()).isEqualTo(start.plusMinutes(2));
        Account account = reloadAccount(user);
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        assertThat(positionRepository.findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)).isEmpty();
        assertThat(response.trading().position()).isNull();
    }

    @Test
    void 여러_캔들을_advance_할_때_중간에_청산되면_closedAt은_청산_캔들_기준이고_currentTime은_마지막_캔들_기준이다() {
        User user = createUserWithAccount("user-liquidation-multi-candle");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000", "100.00000000", "100.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "100.00000000", "101.00000000", "95.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(2), "100.00000000", "101.00000000", "91.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(3), "100.00000000", "101.00000000", "89.00000000", "95.00000000");
        saveCandle(asset, start.plusMinutes(4), "95.00000000", "96.00000000", "94.00000000", "95.00000000");
        saveCandle(asset, start.plusMinutes(5), "95.00000000", "96.00000000", "94.00000000", "95.00000000");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                price("100000.00000000")
        ));
        Long positionId = orderService.createMarketOrder(
                user.getId(),
                new MarketOrderCreateRequest("BUY", price("1000.00000000"), 10)
        ).positionId();

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 5);

        Position position = positionRepository.findById(positionId).orElseThrow();
        assertThat(position.getStatus()).isEqualTo(PositionStatus.LIQUIDATED);
        assertThat(position.getClosedAt()).isEqualTo(start.plusMinutes(4));
        assertThat(simulation.getCurrentTime()).isEqualTo(start.plusMinutes(6));
        assertThat(response.candlesByTimeframe().get("1m")).hasSize(5);
        assertThat(response.trading().position()).isNull();
    }

    @Test
    void advance_중_BUY_지정가_주문이_체결되면_LONG_포지션을_생성하고_잠긴_증거금을_사용한다() {
        User user = createUserWithAccount("user-limit-advance-long");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000", "100.00000000", "100.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "100.00000000", "101.00000000", "94.00000000", "100.00000000");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                price("100000.00000000")
        ));
        Long orderId = orderService.createLimitOrder(
                user.getId(),
                new LimitOrderCreateRequest("BUY", price("1000.00000000"), 10, price("95.00000000"))
        ).orderId();

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 1);

        Order order = orderRepository.findById(orderId).orElseThrow();
        Position position = positionRepository.findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)
                .orElseThrow();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.EXECUTED);
        assertThat(order.getExecutedPrice()).isEqualByComparingTo("95.00000000");
        assertThat(order.getExecutedAt()).isEqualTo(start.plusMinutes(2));
        assertThat(position.getSide()).isEqualTo(PositionSide.LONG);
        assertThat(position.getEntryPrice()).isEqualByComparingTo("95.00000000");
        assertThat(position.getQuantity()).isEqualByComparingTo("105.26315789");
        assertThat(position.getLiquidationPrice()).isEqualByComparingTo("85.50000000");
        Account account = reloadAccount(user);
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        assertThat(account.getLockedBalance()).isEqualByComparingTo("0.00000000");
        assertThat(response.trading().position().side()).isEqualTo(PositionSide.LONG);
        assertThat(response.trading().orders().get(0).limitPrice()).isEqualByComparingTo("95.00000000");
        assertThat(response.trading().orders().get(0).status()).isEqualTo(OrderStatus.EXECUTED);
        assertThat(positionExecutionRepository.findAllByPositionIds(List.of(position.getId())))
                .singleElement()
                .satisfies(execution -> {
                    assertThat(execution.getOrder().getId()).isEqualTo(orderId);
                    assertThat(execution.getAction()).isEqualTo(PositionExecutionAction.OPEN);
                });
    }

    @Test
    void advance_중_SELL_지정가_주문이_체결되면_SHORT_포지션을_생성한다() {
        User user = createUserWithAccount("user-limit-advance-short");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000", "100.00000000", "100.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "100.00000000", "106.00000000", "99.00000000", "100.00000000");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                price("100000.00000000")
        ));
        Long orderId = orderService.createLimitOrder(
                user.getId(),
                new LimitOrderCreateRequest("SELL", price("1000.00000000"), 10, price("105.00000000"))
        ).orderId();

        simulationService.advanceSimulationByUserId(user.getId(), 1);

        Order order = orderRepository.findById(orderId).orElseThrow();
        Position position = positionRepository.findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)
                .orElseThrow();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.EXECUTED);
        assertThat(order.getExecutedPrice()).isEqualByComparingTo("105.00000000");
        assertThat(position.getSide()).isEqualTo(PositionSide.SHORT);
        assertThat(position.getEntryPrice()).isEqualByComparingTo("105.00000000");
        assertThat(position.getQuantity()).isEqualByComparingTo("95.23809523");
        assertThat(position.getLiquidationPrice()).isEqualByComparingTo("115.50000000");
    }

    @Test
    void 같은_candle에서_지정가_체결과_청산_조건이_함께_충족되면_체결한_뒤_청산한다() {
        User user = createUserWithAccount("user-limit-liquidation-same-candle");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000", "100.00000000", "100.00000000", "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "100.00000000", "100.00000000", "80.00000000", "95.00000000");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                price("100000.00000000")
        ));
        Long orderId = orderService.createLimitOrder(
                user.getId(),
                new LimitOrderCreateRequest("BUY", price("1000.00000000"), 10, price("90.00000000"))
        ).orderId();

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 1);

        Order order = orderRepository.findById(orderId).orElseThrow();
        Position position = positionRepository.findAll().stream()
                .filter(candidate -> candidate.getSimulation().getId().equals(simulation.getId()))
                .findFirst()
                .orElseThrow();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.EXECUTED);
        assertThat(position.getStatus()).isEqualTo(PositionStatus.LIQUIDATED);
        assertThat(position.getEntryPrice()).isEqualByComparingTo("90.00000000");
        assertThat(position.getExitPrice()).isEqualByComparingTo("81.00000000");
        assertThat(position.getClosedAt()).isEqualTo(start.plusMinutes(2));
        Account account = reloadAccount(user);
        assertThat(account.getAvailableBalance()).isEqualByComparingTo("99000.00000000");
        assertThat(account.getLockedBalance()).isEqualByComparingTo("0.00000000");
        assertThat(response.trading().position()).isNull();
    }

    @Test
    void 대기중인_지정가_주문이_있으면_simulation을_종료할_수_없다() {
        User user = createUserWithAccount("user-limit-finish-blocked");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start);
        simulationRepository.save(Simulation.create(
                user,
                asset,
                start.plusMinutes(1),
                price("100000.00000000")
        ));
        orderService.createLimitOrder(
                user.getId(),
                new LimitOrderCreateRequest("BUY", price("1000.00000000"), 10, price("90.00000000"))
        );

        assertThatThrownBy(() -> simulationService.finishSimulationByUserId(user.getId()))
                .isInstanceOf(SimulationPendingOrderExistsException.class)
                .hasMessage("대기 중인 지정가 주문이 있어 시뮬레이션을 종료할 수 없습니다.");
    }

    @Test
    void advance_response_contains_only_newly_revealed_candles() {
        User user = createUserWithAccount("user-advance-delta");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        for (int i = 0; i < 10; i++) {
            saveCandle(asset, start.plusMinutes(i), String.valueOf(100 + i));
        }
        saveCandle(asset, "5m", start, "500");
        saveCandle(asset, "5m", start.plusMinutes(5), "505");
        Simulation simulation = Simulation.create(
                user,
                asset,
                start,
                new BigDecimal("100000.00000000")
        );
        simulation.changeCurrentTime(start.plusMinutes(5));
        simulationRepository.save(simulation);

        SimulationAdvanceResponse response = simulationService.advanceSimulationByUserId(user.getId(), 5);
        List<SimulationCandleResponse> oneMinuteCandles = response.candlesByTimeframe().get("1m");
        List<SimulationCandleResponse> fiveMinuteCandles = response.candlesByTimeframe().get("5m");

        assertThat(simulation.getCurrentTime()).isEqualTo(start.plusMinutes(10));
        assertThat(oneMinuteCandles).hasSize(5);
        assertThat(oneMinuteCandles).extracting("openPrice")
                .containsExactly(price("105"), price("106"), price("107"), price("108"), price("109"));
        assertThat(fiveMinuteCandles).hasSize(1);
        assertThat(fiveMinuteCandles).extracting("openPrice")
                .containsExactly(price("505"));
    }

    private User createUserWithAccount(String username) {
        User user = userRepository.save(User.create(username, "password", "이삭"));
        Account account = accountRepository.save(Account.createInitial(user, new BigDecimal("100000.00000000")));
        entityManager.flush();
        entityManager.detach(account);
        return user;
    }

    private Account reloadAccount(User user) {
        entityManager.flush();
        entityManager.clear();
        return accountRepository.findByUserId(user.getId()).orElseThrow();
    }

    private void saveCandle(Asset asset, LocalDateTime openTime) {
        saveCandle(asset, openTime, "100");
    }

    private void saveCandle(Asset asset, LocalDateTime openTime, String openPrice) {
        saveCandle(asset, openTime, openPrice, "101", "99", "100.5");
    }

    private void saveCandle(Asset asset, String timeframe, LocalDateTime openTime, String openPrice) {
        saveCandle(asset, timeframe, openTime, openPrice, "101", "99", "100.5");
    }

    private void saveCandle(
            Asset asset,
            LocalDateTime openTime,
            String openPrice,
            String highPrice,
            String lowPrice,
            String closePrice
    ) {
        saveCandle(asset, "1m", openTime, openPrice, highPrice, lowPrice, closePrice);
    }

    private void saveCandle(
            Asset asset,
            String timeframe,
            LocalDateTime openTime,
            String openPrice,
            String highPrice,
            String lowPrice,
            String closePrice
    ) {
        candleRepository.save(Candle.create(
                asset,
                timeframe,
                openTime,
                openTime.plusMinutes(minutesOf(timeframe)).minusSeconds(1),
                price(openPrice),
                price(highPrice),
                price(lowPrice),
                price(closePrice),
                price("10"),
                price("1000")
        ));
    }

    private long minutesOf(String timeframe) {
        return switch (timeframe) {
            case "5m" -> 5L;
            case "15m" -> 15L;
            case "30m" -> 30L;
            case "1h" -> 60L;
            case "6h" -> 360L;
            case "1d" -> 1_440L;
            default -> 1L;
        };
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }
}
