package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.ai.AiReportCandleContext;
import com.goldenhamster.whatif.dto.ai.AiReportContext;
import com.goldenhamster.whatif.dto.ai.AiReportExecutionContext;
import com.goldenhamster.whatif.dto.ai.AiReportMarketContext;
import com.goldenhamster.whatif.dto.ai.AiReportPositionContext;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionExecution;
import com.goldenhamster.whatif.entity.PositionExecutionAction;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.simulation.SimulationStatsNotFoundException;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.PositionExecutionRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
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
class AiReportContextServiceIntegrationTest {

    @Autowired
    private AiReportContextService aiReportContextService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private SimulationStatsRepository simulationStatsRepository;

    @Autowired
    private PositionRepository positionRepository;

    @Autowired
    private PositionExecutionRepository positionExecutionRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Test
    void 종료된_simulation의_AI_report_context를_생성한다() {
        User user = userRepository.save(User.create("ai-context-user", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime openedAt = LocalDateTime.of(2021, 1, 10, 0, 0);
        LocalDateTime end = openedAt.plusHours(1);
        Simulation simulation = saveClosedSimulation(user, asset, start, end);
        saveStats(simulation);
        LocalDateTime closedAt = openedAt.plusMinutes(30);
        Position position = saveClosedPosition(user, asset, simulation, openedAt, closedAt);
        savePositionExecutions(user, asset, simulation, position, openedAt, closedAt);
        saveCandles(asset, "1m", openedAt.minusMinutes(30), 30, 1);
        saveCandles(asset, "5m", openedAt.minusMinutes(120), 24, 5);
        saveCandles(asset, "15m", openedAt.minusMinutes(240), 16, 15);
        saveCandles(asset, "30m", openedAt.minusMinutes(360), 12, 30);
        saveCandles(asset, "1h", openedAt.minusHours(12), 12, 60);
        saveCandles(asset, "6h", openedAt.minusHours(48), 8, 360);
        saveCandles(asset, "1d", openedAt.minusDays(8), 8, 1_440);

        AiReportContext context = aiReportContextService.buildContext(simulation.getId());

        assertThat(context.simulation().simulationId()).isEqualTo(simulation.getId());
        assertThat(context.simulation().assetSymbol()).isEqualTo("BTC");
        assertThat(context.simulation().startTime()).isEqualTo(start);
        assertThat(context.simulation().endTime()).isEqualTo(end);
        assertThat(context.simulation().initialAsset()).isEqualByComparingTo("100000.00000000");
        assertThat(context.simulation().finalAsset()).isEqualByComparingTo("110000.00000000");
        assertThat(context.simulation().profitRate()).isEqualByComparingTo("10.0000");
        assertThat(context.stats().tradeCount()).isEqualTo(1);
        assertThat(context.positions()).hasSize(1);
        assertThat(context.positions().get(0).entryPrice()).isEqualByComparingTo("100.00000000");
        assertThat(context.positions().get(0).realizedPnl()).isEqualByComparingTo("100.00000000");
        assertThat(context.positions().get(0).executions())
                .extracting(AiReportExecutionContext::action)
                .containsExactly(PositionExecutionAction.OPEN, PositionExecutionAction.CLOSE);
        assertThat(context.positions().get(0).executions().get(1).realizedPnl())
                .isEqualByComparingTo("100.00000000");

        Map<String, AiReportMarketContext> marketContextByTimeframe = context.positions().get(0)
                .marketContexts()
                .stream()
                .collect(Collectors.toMap(AiReportMarketContext::timeframe, Function.identity()));
        assertThat(marketContextByTimeframe).containsOnlyKeys("1m", "5m", "15m", "30m", "1h", "6h", "1d");
        assertThat(marketContextByTimeframe.get("1m").candles()).hasSize(30);
        assertThat(marketContextByTimeframe.get("1m").candles())
                .extracting(AiReportCandleContext::openTime)
                .isSorted();
        assertThat(marketContextByTimeframe.get("5m").candles()).hasSize(24);
        assertThat(marketContextByTimeframe.get("15m").candles()).hasSize(16);
        assertThat(marketContextByTimeframe.get("30m").candles()).hasSize(12);
        assertThat(marketContextByTimeframe.get("1h").candles()).hasSize(12);
        assertThat(marketContextByTimeframe.get("6h").candles()).hasSize(8);
        assertThat(marketContextByTimeframe.get("1d").candles()).hasSize(8);
    }

    @Test
    void 종료되지_않은_simulation이면_AI_report_context_생성에_실패한다() {
        User user = userRepository.save(User.create("ai-context-active-user", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 1, 0, 0),
                price("100000.00000000")
        ));

        assertThatThrownBy(() -> aiReportContextService.buildContext(simulation.getId()))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("종료된 시뮬레이션만 AI 리포트 context를 생성할 수 있습니다.");
    }

    @Test
    void stats가_없으면_AI_report_context_생성에_실패한다() {
        User user = userRepository.save(User.create("ai-context-no-stats-user", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        Simulation simulation = saveClosedSimulation(user, asset, start, start.plusHours(1));

        assertThatThrownBy(() -> aiReportContextService.buildContext(simulation.getId()))
                .isInstanceOf(SimulationStatsNotFoundException.class);
    }

    @Test
    void 일부_timeframe_candle이_없어도_AI_report_context를_생성한다() {
        User user = userRepository.save(User.create("ai-context-empty-candle-user", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime openedAt = start.plusDays(1);
        Simulation simulation = saveClosedSimulation(user, asset, start, openedAt.plusHours(1));
        saveStats(simulation);
        saveClosedPosition(user, asset, simulation, openedAt, openedAt.plusMinutes(30));
        saveCandles(asset, "1m", openedAt.minusMinutes(2), 2, 1);

        AiReportContext context = aiReportContextService.buildContext(simulation.getId());

        Map<String, AiReportMarketContext> marketContextByTimeframe = context.positions().get(0)
                .marketContexts()
                .stream()
                .collect(Collectors.toMap(AiReportMarketContext::timeframe, Function.identity()));
        assertThat(marketContextByTimeframe.get("1m").candles()).hasSize(2);
        assertThat(marketContextByTimeframe.get("5m").candles()).isEmpty();
    }

    @Test
    void AI_report_거래_번호는_포지션_ID가_아니라_진입_시간순으로_부여한다() {
        User user = userRepository.save(User.create("ai-context-trade-number-user", "password", "닉네임"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime firstOpenedAt = start.plusDays(1);
        LocalDateTime secondOpenedAt = firstOpenedAt.plusHours(1);
        Simulation simulation = saveClosedSimulation(
                user,
                asset,
                start,
                secondOpenedAt.plusHours(1)
        );
        saveStats(simulation, 2);
        saveClosedPosition(
                user,
                asset,
                simulation,
                secondOpenedAt,
                secondOpenedAt.plusMinutes(10)
        );
        saveClosedPosition(
                user,
                asset,
                simulation,
                firstOpenedAt,
                firstOpenedAt.plusMinutes(10)
        );

        AiReportContext context = aiReportContextService.buildContext(simulation.getId());

        assertThat(context.positions())
                .extracting(AiReportPositionContext::tradeNumber)
                .containsExactly(1, 2);
        assertThat(context.positions())
                .extracting(AiReportPositionContext::openedAt)
                .containsExactly(firstOpenedAt, secondOpenedAt);
    }

    private Simulation saveClosedSimulation(User user, Asset asset, LocalDateTime start, LocalDateTime end) {
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                price("100000.00000000")
        ));
        simulation.changeCurrentTime(end);
        simulation.finish(price("110000.00000000"), price("10.0000"), end.plusMinutes(1));
        return simulation;
    }

    private void saveStats(Simulation simulation) {
        saveStats(simulation, 1);
    }

    private void saveStats(Simulation simulation, int tradeCount) {
        simulationStatsRepository.save(SimulationStats.create(
                simulation,
                tradeCount,
                tradeCount,
                0,
                tradeCount,
                0,
                0,
                10,
                price("10.0000"),
                price("5.0000"),
                price("100.0000"),
                price("100.0000"),
                price("100.00000000"),
                null,
                null,
                1_800L
        ));
    }

    private Position saveClosedPosition(
            User user,
            Asset asset,
            Simulation simulation,
            LocalDateTime openedAt,
            LocalDateTime closedAt
    ) {
        Position position = Position.open(
                user,
                asset,
                simulation,
                PositionSide.LONG,
                price("10.00000000"),
                price("100.00000000"),
                10,
                price("100.00000000"),
                openedAt
        );
        position.closeBy(price("10.00000000"), price("110.00000000"), closedAt);
        return positionRepository.save(position);
    }

    private void savePositionExecutions(
            User user,
            Asset asset,
            Simulation simulation,
            Position position,
            LocalDateTime openedAt,
            LocalDateTime closedAt
    ) {
        Order openOrder = orderRepository.save(Order.marketExecuted(
                user,
                asset,
                simulation,
                OrderSide.BUY,
                price("10.00000000"),
                10,
                price("100.00000000"),
                price("100.00000000"),
                openedAt
        ));
        Order closeOrder = orderRepository.save(Order.marketExecuted(
                user,
                asset,
                simulation,
                OrderSide.SELL,
                price("10.00000000"),
                10,
                price("110.00000000"),
                price("100.00000000"),
                closedAt
        ));
        positionExecutionRepository.save(PositionExecution.create(
                position,
                openOrder,
                PositionExecutionAction.OPEN,
                price("10.00000000"),
                price("100.00000000"),
                null
        ));
        positionExecutionRepository.save(PositionExecution.create(
                position,
                closeOrder,
                PositionExecutionAction.CLOSE,
                price("10.00000000"),
                price("100.00000000"),
                price("100.00000000")
        ));
    }

    private void saveCandles(Asset asset, String timeframe, LocalDateTime firstOpenTime, int count, long minutes) {
        for (int index = 0; index < count; index++) {
            LocalDateTime openTime = firstOpenTime.plusMinutes(minutes * index);
            BigDecimal price = price(String.valueOf(100 + index));
            candleRepository.save(Candle.create(
                    asset,
                    timeframe,
                    openTime,
                    openTime.plusMinutes(minutes).minusSeconds(1),
                    price,
                    price.add(BigDecimal.ONE),
                    price.subtract(BigDecimal.ONE),
                    price,
                    price("10.00000000"),
                    price("1000.00000000")
            ));
        }
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }
}
