package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.dto.ai.response.AiReportRequestResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationAdvanceResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationCandlePageResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationCandlesResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationDetailResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationFinishResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationHistoryCandlesResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationListResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationTradingPositionResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationTradingResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.account.AccountNotFoundException;
import com.goldenhamster.whatif.exception.asset.AssetNotFoundException;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.candle.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.simulation.SimulationAlreadyClosedException;
import com.goldenhamster.whatif.exception.simulation.SimulationAlreadyExistsException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.exception.simulation.SimulationOpenPositionExistsException;
import com.goldenhamster.whatif.exception.simulation.SimulationPendingOrderExistsException;
import com.goldenhamster.whatif.exception.user.UserNotFoundException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SimulationService {

    private static final String DEFAULT_ASSET_SYMBOL = "BTC";
    private static final String BASE_TIMEFRAME = "1m";
    private static final List<String> SUPPORTED_CANDLE_TIMEFRAMES = List.of(
            "1m", "5m", "15m", "30m", "1h", "6h", "1d"
    );
    private static final LocalDateTime MIN_RANDOM_START_TIME = LocalDateTime.of(2020, 1, 1, 0, 0);
    private static final Set<Integer> ALLOWED_ADVANCE_COUNTS = Set.of(1, 5, 20, 50, 100);
    private static final int VISIBLE_BASE_CANDLE_LIMIT = 100;
    private static final int DEFAULT_CANDLE_PAGE_SIZE = 500;
    private static final int MAX_CANDLE_PAGE_SIZE = 1_000;
    private static final int RECENT_ORDER_LIMIT = 20;
    private static final long BASE_TIMEFRAME_MINUTES = 1L;
    private static final int MONEY_SCALE = 8;
    private static final int PROFIT_RATE_SCALE = 4;
    private static final BigDecimal PERCENT = BigDecimal.valueOf(100);

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final AssetRepository assetRepository;
    private final CandleRepository candleRepository;
    private final OrderRepository orderRepository;
    private final PositionRepository positionRepository;
    private final SimulationRepository simulationRepository;
    private final SimulationStatsRepository simulationStatsRepository;
    private final CandleQueryService candleQueryService;
    private final OrderService orderService;
    private final SimulationStatsService simulationStatsService;
    private final AiReportRequestService aiReportRequestService;

    public SimulationResponse getActiveSimulationByUserId(Long userId) {
        Simulation simulation = findActiveSimulationByUserId(userId);

        return SimulationResponse.from(simulation);
    }

    public SimulationListResponse findSimulationsByUserId(Long userId) {
        List<Simulation> simulations = simulationRepository.findSimulationsByUserId(userId);
        return SimulationListResponse.of(simulations, findStatsBySimulationIds(simulations));
    }

    public SimulationDetailResponse getSimulationById(Long userId, Long simulationId) {
        Simulation simulation = findSimulationById(simulationId);
        validateOwner(userId, simulation);

        if (simulation.isActive()) {
            return SimulationDetailResponse.of(simulation, null, List.of(), List.of());
        }

        SimulationStats stats = simulationStatsRepository.findBySimulationId(simulationId)
                .orElse(null);
        List<Order> orders = orderRepository.findOrderHistoryBySimulationId(simulationId);
        List<Position> positions = positionRepository.findPositionHistoryBySimulationId(simulationId);
        return SimulationDetailResponse.of(simulation, stats, orders, positions);
    }

    public SimulationCandlePageResponse getSimulationCandlePageById(
            Long userId,
            Long simulationId,
            LocalDateTime before,
            Integer limit
    ) {
        Simulation simulation = findSimulationById(simulationId);
        validateOwner(userId, simulation);
        validateActiveSimulation(simulation);
        return getVisibleChartCandlePage(simulation, before, resolveCandlePageSize(limit));
    }

    public SimulationHistoryCandlesResponse getSimulationCandlesById(
            Long userId,
            Long simulationId,
            String timeframe
    ) {
        validateHistoryCandleRequest(timeframe);

        Simulation simulation = findSimulationById(simulationId);
        validateOwner(userId, simulation);
        validateClosedSimulationForHistory(simulation);

        List<Candle> candles = candleRepository.findCandlesBetween(
                simulation.getAsset().getSymbol(),
                timeframe,
                simulation.getStartTime(),
                simulation.getEndTime()
        );
        if (candles.isEmpty()) {
            throw new CandleDataNotFoundException("시뮬레이션 캔들 데이터가 없습니다.");
        }

        return SimulationHistoryCandlesResponse.of(timeframe, candles);
    }

    public SimulationTradingResponse getSimulationTradingByUserId(Long userId) {
        Simulation simulation = findActiveSimulationByUserId(userId);
        return toTradingResponse(userId, simulation);
    }

    public SimulationTradingResponse getSimulationTradingById(Long userId, Long simulationId) {
        Simulation simulation = findSimulationById(simulationId);
        validateOwner(userId, simulation);
        validateActiveSimulation(simulation);
        return toTradingResponse(userId, simulation);
    }

    @Transactional
    public SimulationAdvanceResponse advanceSimulationByUserId(Long userId, int count) {
        validateAdvanceCount(count);

        Simulation simulation = getActiveSimulationByUserIdForUpdate(userId);
        return advanceSimulation(userId, count, simulation);
    }

    @Transactional
    public SimulationAdvanceResponse advanceSimulationById(Long userId, Long simulationId, int count) {
        validateAdvanceCount(count);

        Simulation simulation = getSimulationByIdForUpdate(simulationId);
        validateOwner(userId, simulation);
        return advanceSimulation(userId, count, simulation);
    }

    private SimulationAdvanceResponse advanceSimulation(Long userId, int count, Simulation simulation) {
        validateActiveSimulation(simulation);
        String assetSymbol = simulation.getAsset().getSymbol();
        LocalDateTime previousCurrentTime = simulation.getCurrentTime();
        List<Candle> candles = candleQueryService.findNextCandlesFrom(
                assetSymbol,
                BASE_TIMEFRAME,
                previousCurrentTime,
                count
        );
        if (candles.isEmpty()) {
            throw new CandleDataNotFoundException("진행할 캔들 데이터가 없습니다.");
        }

        List<Order> pendingOrders = new ArrayList<>(
                orderRepository.findPendingLimitOrdersBySimulationId(simulation.getId())
        );
        Position currentPosition = positionRepository
                .findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)
                .orElse(null);
        currentPosition = processOrdersAndLiquidation(simulation, candles, pendingOrders, currentPosition);
        LocalDateTime nextCurrentTime = calculateCandleAvailableTime(candles.get(candles.size() - 1));
        simulation.changeCurrentTime(nextCurrentTime);
        log.info(
                "Simulation advanced",
                kv("user_id", userId),
                kv("simulation_id", simulation.getId()),
                kv("requested_count", count),
                kv("advanced_count", candles.size()),
                kv("current_time", simulation.getCurrentTime())
        );

        return SimulationAdvanceResponse.of(
                getAdvancedChartCandles(simulation, previousCurrentTime, nextCurrentTime, candles),
                toTradingResponse(userId, simulation, currentPosition)
        );
    }

    @Transactional
    public SimulationFinishResponse finishSimulationByUserId(Long userId) {
        Simulation simulation = getActiveSimulationByUserIdForUpdate(userId);
        return finishSimulation(userId, simulation);
    }

    @Transactional
    public SimulationFinishResponse finishSimulationById(Long userId, Long simulationId) {
        Simulation simulation = getSimulationByIdForUpdate(simulationId);
        validateOwner(userId, simulation);
        return finishSimulation(userId, simulation);
    }

    private SimulationFinishResponse finishSimulation(Long userId, Simulation simulation) {
        validateActiveSimulation(simulation);
        validateNoOpenPosition(simulation);
        validateNoPendingLimitOrder(simulation);

        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(AccountNotFoundException::new);
        BigDecimal finalAsset = calculateFinalAsset(account);
        BigDecimal profitRate = calculateSimulationProfitRate(finalAsset, simulation.getInitialAsset());
        simulation.finish(finalAsset, profitRate, LocalDateTime.now());
        simulationStatsService.createStats(simulation);
        AiReportRequestResponse aiReportRequest = aiReportRequestService.request(userId, simulation);
        log.info(
                "Simulation finished",
                kv("user_id", userId),
                kv("simulation_id", simulation.getId()),
                kv("status", simulation.getStatus()),
                kv("ended_at", simulation.getEndTime())
        );

        return SimulationFinishResponse.of(simulation, aiReportRequest.requestStatus());
    }

    @Transactional
    public SimulationResponse createSimulation(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(UserNotFoundException::new);
        validateActiveSimulationNotExists(userId);

        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(AccountNotFoundException::new);
        Asset asset = assetRepository.findBySymbol(DEFAULT_ASSET_SYMBOL)
                .orElseThrow(AssetNotFoundException::new);

        LocalDateTime startTime = selectRandomStartTime();
        BigDecimal initialAsset = account.getAvailableBalance();
        Simulation simulation = saveSimulation(user, asset, startTime, initialAsset);
        log.info(
                "Simulation created",
                kv("user_id", userId),
                kv("simulation_id", simulation.getId()),
                kv("asset_symbol", asset.getSymbol())
        );

        return SimulationResponse.from(simulation);
    }

    private void validateActiveSimulationNotExists(Long userId) {
        if (simulationRepository.existsByUserIdAndStatus(userId, SimulationStatus.ACTIVE)) {
            throw new SimulationAlreadyExistsException();
        }
    }

    private void validateHistoryCandleRequest(String timeframe) {
        if (!SUPPORTED_CANDLE_TIMEFRAMES.contains(timeframe)) {
            throw new BadRequestException("지원하지 않는 timeframe입니다.");
        }
    }

    private void validateAdvanceCount(int count) {
        if (!ALLOWED_ADVANCE_COUNTS.contains(count)) {
            throw new BadRequestException("지원하지 않는 진행 단위입니다.");
        }
    }

    private int resolveCandlePageSize(Integer limit) {
        if (limit == null) {
            return DEFAULT_CANDLE_PAGE_SIZE;
        }
        if (limit < 1 || limit > MAX_CANDLE_PAGE_SIZE) {
            throw new BadRequestException("캔들 페이지 크기는 1 이상 1000 이하여야 합니다.");
        }
        return limit;
    }

    private Simulation findActiveSimulationByUserId(Long userId) {
        return simulationRepository.findByUserIdAndStatus(userId, SimulationStatus.ACTIVE)
                .orElseThrow(SimulationNotFoundException::new);
    }

    private Simulation getActiveSimulationByUserIdForUpdate(Long userId) {
        return simulationRepository.findActiveByUserIdForUpdate(userId)
                .orElseThrow(SimulationNotFoundException::new);
    }

    private Simulation getSimulationByIdForUpdate(Long simulationId) {
        return simulationRepository.findByIdForUpdate(simulationId)
                .orElseThrow(() -> new SimulationNotFoundException("시뮬레이션을 찾을 수 없습니다."));
    }

    private Simulation findSimulationById(Long simulationId) {
        return simulationRepository.findById(simulationId)
                .orElseThrow(() -> new SimulationNotFoundException("시뮬레이션을 찾을 수 없습니다."));
    }

    private Map<Long, SimulationStats> findStatsBySimulationIds(List<Simulation> simulations) {
        List<Long> simulationIds = simulations.stream()
                .map(Simulation::getId)
                .toList();
        if (simulationIds.isEmpty()) {
            return Map.of();
        }

        return simulationStatsRepository.findAllBySimulationIds(simulationIds).stream()
                .collect(Collectors.toMap(stats -> stats.getSimulation().getId(), Function.identity()));
    }

    private void validateOwner(Long userId, Simulation simulation) {
        if (!Objects.equals(simulation.getUser().getId(), userId)) {
            throw new ForbiddenException("시뮬레이션에 접근할 권한이 없습니다.");
        }
    }

    private void validateActiveSimulation(Simulation simulation) {
        if (!simulation.isActive()) {
            throw new SimulationAlreadyClosedException();
        }
    }

    private void validateClosedSimulationForHistory(Simulation simulation) {
        if (simulation.isActive()) {
            throw new BadRequestException("종료된 시뮬레이션만 차트 기록을 조회할 수 있습니다.");
        }
    }

    private void validateNoOpenPosition(Simulation simulation) {
        if (positionRepository.existsBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)) {
            throw new SimulationOpenPositionExistsException();
        }
    }

    private void validateNoPendingLimitOrder(Simulation simulation) {
        if (orderRepository.existsPendingLimitOrderBySimulationId(simulation.getId())) {
            throw new SimulationPendingOrderExistsException();
        }
    }

    private Position processOrdersAndLiquidation(
            Simulation simulation,
            List<Candle> candles,
            List<Order> pendingOrders,
            Position currentPosition
    ) {
        for (Candle candle : candles) {
            LocalDateTime availableTime = calculateCandleAvailableTime(candle);
            currentPosition = orderService.executePendingLimitOrders(
                    simulation,
                    pendingOrders,
                    currentPosition,
                    candle,
                    availableTime
            );
            currentPosition = processLiquidation(currentPosition, candle, availableTime);
        }
        return currentPosition;
    }

    private Position processLiquidation(Position position, Candle candle, LocalDateTime liquidatedAt) {
        if (position == null) {
            return null;
        }

        if (position.shouldLiquidate(candle)) {
            position.liquidate(liquidatedAt);
            log.info(
                    "Position liquidated",
                    kv("simulation_id", position.getSimulation().getId()),
                    kv("position_id", position.getId()),
                    kv("liquidated_at", liquidatedAt)
            );
            return null;
        }
        return position;
    }

    private SimulationCandlePageResponse getVisibleChartCandlePage(
            Simulation simulation,
            LocalDateTime before,
            int pageSize
    ) {
        String assetSymbol = simulation.getAsset().getSymbol();
        List<Candle> initialCandles = candleQueryService.findLatestCandlesBefore(
                assetSymbol,
                BASE_TIMEFRAME,
                simulation.getStartTime(),
                VISIBLE_BASE_CANDLE_LIMIT
        );
        if (initialCandles.isEmpty()) {
            throw new CandleDataNotFoundException("시뮬레이션 캔들 데이터가 없습니다.");
        }

        LocalDateTime visibleLowerBound = initialCandles.get(0).getOpenTime();
        LocalDateTime pageUpperBound = resolveCandlePageUpperBound(before, simulation.getCurrentTime());
        List<Candle> pageCandidates = candleRepository.findCandlePageBefore(
                assetSymbol,
                BASE_TIMEFRAME,
                visibleLowerBound,
                pageUpperBound,
                PageRequest.of(0, pageSize + 1)
        );
        boolean hasMore = pageCandidates.size() > pageSize;
        List<Candle> baseCandles = new ArrayList<>(
                pageCandidates.subList(0, Math.min(pageSize, pageCandidates.size()))
        );
        Collections.reverse(baseCandles);

        if (baseCandles.isEmpty()) {
            return SimulationCandlePageResponse.of(
                    simulation.getStartTime(),
                    emptyCandlesByTimeframe(),
                    null,
                    false
            );
        }

        LocalDateTime windowStart = baseCandles.get(0).getOpenTime();
        LocalDateTime windowEnd = calculateCandleAvailableTime(baseCandles.get(baseCandles.size() - 1));
        Map<String, List<Candle>> candlesByTimeframe = new LinkedHashMap<>();
        for (String timeframe : SUPPORTED_CANDLE_TIMEFRAMES) {
            if (BASE_TIMEFRAME.equals(timeframe)) {
                candlesByTimeframe.put(timeframe, baseCandles);
                continue;
            }

            candlesByTimeframe.put(
                    timeframe,
                    candleQueryService.findCandlesOverlapping(
                            assetSymbol,
                            timeframe,
                            windowStart,
                            windowEnd
                    )
            );
        }

        LocalDateTime nextCursor = hasMore ? baseCandles.get(0).getOpenTime() : null;
        return SimulationCandlePageResponse.of(
                simulation.getStartTime(),
                candlesByTimeframe,
                nextCursor,
                hasMore
        );
    }

    private LocalDateTime resolveCandlePageUpperBound(
            LocalDateTime before,
            LocalDateTime currentTime
    ) {
        if (before == null || before.isAfter(currentTime)) {
            return currentTime;
        }
        return before;
    }

    private Map<String, List<Candle>> emptyCandlesByTimeframe() {
        Map<String, List<Candle>> candlesByTimeframe = new LinkedHashMap<>();
        SUPPORTED_CANDLE_TIMEFRAMES.forEach(timeframe -> candlesByTimeframe.put(timeframe, List.of()));
        return candlesByTimeframe;
    }

    private SimulationCandlesResponse getAdvancedChartCandles(
            Simulation simulation,
            LocalDateTime previousCurrentTime,
            LocalDateTime nextCurrentTime,
            List<Candle> baseCandles
    ) {
        String assetSymbol = simulation.getAsset().getSymbol();
        Map<String, List<Candle>> candlesByTimeframe = new LinkedHashMap<>();
        for (String timeframe : SUPPORTED_CANDLE_TIMEFRAMES) {
            if (BASE_TIMEFRAME.equals(timeframe)) {
                candlesByTimeframe.put(timeframe, baseCandles);
                continue;
            }
            if (!crossesTimeframeBoundary(timeframe, previousCurrentTime, nextCurrentTime)) {
                candlesByTimeframe.put(timeframe, List.of());
                continue;
            }

            candlesByTimeframe.put(
                    timeframe,
                    candleQueryService.findCandlesOverlapping(
                            assetSymbol,
                            timeframe,
                            previousCurrentTime,
                            nextCurrentTime
                    )
            );
        }

        return SimulationCandlesResponse.of(simulation.getStartTime(), candlesByTimeframe);
    }

    private boolean crossesTimeframeBoundary(
            String timeframe,
            LocalDateTime previousCurrentTime,
            LocalDateTime nextCurrentTime
    ) {
        long timeframeSeconds = Duration.ofMinutes(minutesOf(timeframe)).toSeconds();
        long previousTimeframe = Math.floorDiv(
                previousCurrentTime.toEpochSecond(ZoneOffset.UTC),
                timeframeSeconds
        );
        long nextTimeframe = Math.floorDiv(
                nextCurrentTime.toEpochSecond(ZoneOffset.UTC),
                timeframeSeconds
        );
        return previousTimeframe < nextTimeframe;
    }

    private long minutesOf(String timeframe) {
        return switch (timeframe) {
            case "1m" -> 1L;
            case "5m" -> 5L;
            case "15m" -> 15L;
            case "30m" -> 30L;
            case "1h" -> 60L;
            case "6h" -> 360L;
            case "1d" -> 1_440L;
            default -> throw new IllegalArgumentException("Unsupported timeframe: " + timeframe);
        };
    }

    private LocalDateTime calculateCandleAvailableTime(Candle candle) {
        return candle.getOpenTime().plusMinutes(BASE_TIMEFRAME_MINUTES);
    }

    private SimulationTradingResponse toTradingResponse(Long userId, Simulation simulation) {
        Position currentPosition = positionRepository
                .findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)
                .orElse(null);
        return toTradingResponse(userId, simulation, currentPosition);
    }

    private SimulationTradingResponse toTradingResponse(
            Long userId,
            Simulation simulation,
            Position currentPosition
    ) {
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(AccountNotFoundException::new);
        SimulationTradingPositionResponse position = currentPosition == null
                ? null
                : toTradingPositionResponse(simulation, currentPosition);
        List<Order> orders = orderRepository.findRecentOrdersBySimulationId(
                simulation.getId(),
                PageRequest.of(0, RECENT_ORDER_LIMIT)
        );
        List<Position> positionHistory = positionRepository.findCompletedPositionsBySimulationId(simulation.getId());

        return SimulationTradingResponse.of(account, position, orders, positionHistory);
    }

    private Simulation saveSimulation(User user, Asset asset, LocalDateTime startTime, BigDecimal initialAsset) {
        try {
            return simulationRepository.saveAndFlush(Simulation.create(user, asset, startTime, initialAsset));
        } catch (DataIntegrityViolationException exception) {
            throw new SimulationAlreadyExistsException();
        }
    }

    private LocalDateTime selectRandomStartTime() {
        Candle firstCandle = candleRepository
                .findEarliestCandle(DEFAULT_ASSET_SYMBOL, BASE_TIMEFRAME)
                .orElseThrow(() -> new CandleDataNotFoundException("BTC 1m 캔들 데이터가 없습니다."));
        Candle lastCandle = candleRepository
                .findLatestCandle(DEFAULT_ASSET_SYMBOL, BASE_TIMEFRAME)
                .orElseThrow(() -> new CandleDataNotFoundException("BTC 1m 캔들 데이터가 없습니다."));

        LocalDateTime dataMinimumStartTime = firstCandle.getOpenTime().plusMinutes(1);
        LocalDateTime minimumStartTime = laterOf(dataMinimumStartTime, MIN_RANDOM_START_TIME);
        LocalDateTime maximumStartTime = lastCandle.getOpenTime();
        if (maximumStartTime.isBefore(MIN_RANDOM_START_TIME)) {
            throw new CandleDataNotFoundException("BTC 1m 캔들 데이터가 없습니다.");
        }
        if (maximumStartTime.isBefore(minimumStartTime)) {
            return minimumStartTime;
        }

        LocalDateTime candidateTime = randomMinuteBetween(minimumStartTime, maximumStartTime);
        return candleRepository
                .findNextCandleFrom(
                        DEFAULT_ASSET_SYMBOL,
                        BASE_TIMEFRAME,
                        candidateTime
                )
                .orElseThrow(() -> new CandleDataNotFoundException("BTC 1m 캔들 데이터가 없습니다."))
                .getOpenTime();
    }

    private LocalDateTime laterOf(LocalDateTime left, LocalDateTime right) {
        return left.isAfter(right) ? left : right;
    }

    private LocalDateTime randomMinuteBetween(LocalDateTime startTime, LocalDateTime endTime) {
        long minutes = ChronoUnit.MINUTES.between(startTime, endTime);
        if (minutes == 0) {
            return startTime;
        }

        long offset = ThreadLocalRandom.current().nextLong(minutes + 1);
        return startTime.plusMinutes(offset);
    }

    private SimulationTradingPositionResponse toTradingPositionResponse(Simulation simulation, Position position) {
        BigDecimal currentPrice = candleQueryService.findLatestCandleBefore(
                simulation.getAsset().getSymbol(),
                BASE_TIMEFRAME,
                simulation.getCurrentTime()
        ).orElseThrow(() -> new CandleDataNotFoundException("포지션 평가에 사용할 캔들 데이터가 없습니다."))
                .getClosePrice();

        BigDecimal unrealizedPnl = calculateUnrealizedPnl(position, currentPrice);
        return SimulationTradingPositionResponse.of(
                position,
                unrealizedPnl,
                calculateProfitRate(unrealizedPnl, position.getMargin())
        );
    }

    private BigDecimal calculateUnrealizedPnl(Position position, BigDecimal currentPrice) {
        if (position.getSide() == PositionSide.LONG) {
            return currentPrice.subtract(position.getEntryPrice())
                    .multiply(position.getQuantity())
                    .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        }
        return position.getEntryPrice().subtract(currentPrice)
                .multiply(position.getQuantity())
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateProfitRate(BigDecimal unrealizedPnl, BigDecimal margin) {
        return unrealizedPnl.divide(margin, 8, RoundingMode.HALF_UP)
                .multiply(PERCENT)
                .setScale(PROFIT_RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateFinalAsset(Account account) {
        return account.getAvailableBalance()
                .add(account.getLockedBalance())
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateSimulationProfitRate(BigDecimal finalAsset, BigDecimal initialAsset) {
        return finalAsset.subtract(initialAsset)
                .divide(initialAsset, 8, RoundingMode.HALF_UP)
                .multiply(PERCENT)
                .setScale(PROFIT_RATE_SCALE, RoundingMode.HALF_UP);
    }
}
