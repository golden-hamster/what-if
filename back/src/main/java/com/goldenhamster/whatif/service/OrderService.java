package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.dto.order.request.LimitOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.request.MarketOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.response.LimitOrderResponse;
import com.goldenhamster.whatif.dto.order.response.MarketOrderResponse;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionCloseResult;
import com.goldenhamster.whatif.entity.PositionExecution;
import com.goldenhamster.whatif.entity.PositionExecutionAction;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.account.AccountNotFoundException;
import com.goldenhamster.whatif.exception.candle.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.account.InsufficientBalanceException;
import com.goldenhamster.whatif.exception.account.InsufficientLockedBalanceException;
import com.goldenhamster.whatif.exception.order.InvalidOrderRequestException;
import com.goldenhamster.whatif.exception.order.InvalidOrderStateException;
import com.goldenhamster.whatif.exception.position.OpenPositionNotFoundException;
import com.goldenhamster.whatif.exception.order.OrderNotFoundException;
import com.goldenhamster.whatif.exception.simulation.SimulationAlreadyClosedException;
import com.goldenhamster.whatif.exception.simulation.SimulationNotFoundException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.PositionExecutionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderService {

    private static final String BASE_TIMEFRAME = "1m";
    private static final int QUANTITY_SCALE = 8;
    private static final Set<Integer> ALLOWED_LEVERAGES = Set.of(1, 2, 5, 10, 20, 50, 100);

    private final SimulationRepository simulationRepository;
    private final AccountRepository accountRepository;
    private final OrderRepository orderRepository;
    private final PositionRepository positionRepository;
    private final PositionExecutionRepository positionExecutionRepository;
    private final CandleQueryService candleQueryService;

    @Transactional
    public MarketOrderResponse createMarketOrder(Long userId, MarketOrderCreateRequest request) {
        Simulation simulation = simulationRepository.findActiveByUserIdForUpdate(userId)
                .orElseThrow(SimulationNotFoundException::new);
        return createMarketOrder(userId, simulation, request);
    }

    @Transactional
    public MarketOrderResponse createMarketOrder(
            Long userId,
            Long simulationId,
            MarketOrderCreateRequest request
    ) {
        Simulation simulation = getSimulationByIdForUpdate(simulationId);
        validateSimulationOwner(userId, simulation);
        return createMarketOrder(userId, simulation, request);
    }

    private MarketOrderResponse createMarketOrder(
            Long userId,
            Simulation simulation,
            MarketOrderCreateRequest request
    ) {
        OrderSide orderSide = parseOrderSide(request.side());
        validateMargin(request.margin());
        validateLeverage(request.leverage());

        validateActiveSimulation(simulation);
        Asset asset = simulation.getAsset();

        Candle executionCandle = candleQueryService.findLatestCandleBefore(
                asset.getSymbol(),
                BASE_TIMEFRAME,
                simulation.getCurrentTime()
        ).orElseThrow(() -> new CandleDataNotFoundException("주문 체결에 사용할 캔들 데이터가 없습니다."));

        BigDecimal executedPrice = executionCandle.getClosePrice();
        BigDecimal orderQuantity = calculateQuantity(request.margin(), request.leverage(), executedPrice);
        validateOrderQuantity(orderQuantity);
        Order order = orderRepository.save(Order.marketExecuted(
                simulation.getUser(),
                asset,
                simulation,
                orderSide,
                orderQuantity,
                request.leverage(),
                executedPrice,
                request.margin(),
                simulation.getCurrentTime()
        ));
        log.info(
                "Market order created",
                kv("user_id", userId),
                kv("simulation_id", simulation.getId()),
                kv("order_id", order.getId()),
                kv("side", orderSide),
                kv("leverage", request.leverage())
        );

        Position currentPosition = positionRepository
                .findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)
                .orElse(null);
        return executeOrder(simulation, order, currentPosition, true).response();
    }

    @Transactional
    public LimitOrderResponse createLimitOrder(Long userId, LimitOrderCreateRequest request) {
        Simulation simulation = simulationRepository.findActiveByUserIdForUpdate(userId)
                .orElseThrow(SimulationNotFoundException::new);
        return createLimitOrder(userId, simulation, request);
    }

    @Transactional
    public LimitOrderResponse createLimitOrder(
            Long userId,
            Long simulationId,
            LimitOrderCreateRequest request
    ) {
        Simulation simulation = getSimulationByIdForUpdate(simulationId);
        validateSimulationOwner(userId, simulation);
        return createLimitOrder(userId, simulation, request);
    }

    private LimitOrderResponse createLimitOrder(
            Long userId,
            Simulation simulation,
            LimitOrderCreateRequest request
    ) {
        OrderSide orderSide = parseOrderSide(request.side());
        validateMargin(request.margin());
        validateLeverage(request.leverage());
        validateLimitPrice(request.limitPrice());

        validateActiveSimulation(simulation);
        Asset asset = simulation.getAsset();

        BigDecimal orderQuantity = calculateQuantity(request.margin(), request.leverage(), request.limitPrice());
        validateOrderQuantity(orderQuantity);
        lockAvailableBalance(userId, request.margin());
        Order order = orderRepository.save(Order.limitPending(
                simulation.getUser(),
                asset,
                simulation,
                orderSide,
                orderQuantity,
                request.leverage(),
                request.limitPrice(),
                request.margin()
        ));
        log.info(
                "Limit order created",
                kv("user_id", userId),
                kv("simulation_id", simulation.getId()),
                kv("order_id", order.getId()),
                kv("side", orderSide),
                kv("leverage", request.leverage())
        );

        return LimitOrderResponse.from(order);
    }

    @Transactional
    public LimitOrderResponse cancelLimitOrder(Long userId, Long orderId) {
        Simulation simulation = simulationRepository.findByOrderIdAndUserIdForUpdate(orderId, userId)
                .orElseThrow(OrderNotFoundException::new);
        return cancelLimitOrder(userId, simulation, orderId);
    }

    @Transactional
    public LimitOrderResponse cancelLimitOrder(Long userId, Long simulationId, Long orderId) {
        Simulation simulation = getSimulationByIdForUpdate(simulationId);
        validateSimulationOwner(userId, simulation);
        return cancelLimitOrder(userId, simulation, orderId);
    }

    private LimitOrderResponse cancelLimitOrder(Long userId, Simulation simulation, Long orderId) {
        validateActiveSimulation(simulation);
        Order order = orderRepository.findByIdAndUserIdAndSimulationId(orderId, userId, simulation.getId())
                .orElseThrow(OrderNotFoundException::new);
        validatePendingLimitOrder(order);

        releaseLockedBalance(userId, order.getMargin());
        order.cancel(simulation.getCurrentTime());
        log.info(
                "Limit order cancelled",
                kv("user_id", userId),
                kv("simulation_id", simulation.getId()),
                kv("order_id", order.getId())
        );

        return LimitOrderResponse.from(order);
    }

    @Transactional
    public Position executePendingLimitOrders(
            Simulation simulation,
            List<Order> pendingOrders,
            Position currentPosition,
            Candle candle,
            LocalDateTime executedAt
    ) {
        Iterator<Order> iterator = pendingOrders.iterator();
        while (iterator.hasNext()) {
            Order order = iterator.next();
            if (order.shouldExecute(candle)) {
                currentPosition = executeLimitOrder(order, simulation, currentPosition, executedAt);
                iterator.remove();
            }
        }
        return currentPosition;
    }

    @Transactional
    public MarketOrderResponse closeAllPosition(Long userId) {
        Simulation simulation = simulationRepository.findActiveByUserIdForUpdate(userId)
                .orElseThrow(SimulationNotFoundException::new);
        return closeAllPosition(userId, simulation);
    }

    @Transactional
    public MarketOrderResponse closeAllPosition(Long userId, Long simulationId) {
        Simulation simulation = getSimulationByIdForUpdate(simulationId);
        validateSimulationOwner(userId, simulation);
        return closeAllPosition(userId, simulation);
    }

    private MarketOrderResponse closeAllPosition(Long userId, Simulation simulation) {
        validateActiveSimulation(simulation);
        Position position = positionRepository.findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)
                .orElseThrow(OpenPositionNotFoundException::new);
        Candle executionCandle = candleQueryService.findLatestCandleBefore(
                simulation.getAsset().getSymbol(),
                BASE_TIMEFRAME,
                simulation.getCurrentTime()
        ).orElseThrow(() -> new CandleDataNotFoundException("주문 체결에 사용할 캔들 데이터가 없습니다."));

        BigDecimal executedPrice = executionCandle.getClosePrice();
        BigDecimal orderQuantity = position.getQuantity();
        BigDecimal orderMargin = position.getMargin();
        Order order = orderRepository.save(Order.marketExecuted(
                simulation.getUser(),
                simulation.getAsset(),
                simulation,
                oppositeSide(position.getSide()),
                orderQuantity,
                position.getLeverage(),
                executedPrice,
                orderMargin,
                simulation.getCurrentTime()
        ));
        PositionCloseResult closeResult = position.closeBy(
                orderQuantity,
                executedPrice,
                simulation.getCurrentTime()
        );
        savePositionExecution(
                position,
                order,
                PositionExecutionAction.CLOSE,
                closeResult.closedQuantity(),
                closeResult.closedMargin(),
                closeResult.realizedPnl()
        );
        depositAvailableBalance(userId, closeResult.closedMargin().add(closeResult.realizedPnl()));
        log.info(
                "Position closed",
                kv("user_id", userId),
                kv("simulation_id", simulation.getId()),
                kv("order_id", order.getId()),
                kv("position_id", position.getId())
        );

        return MarketOrderResponse.of(order, position, closeResult);
    }

    private Simulation getSimulationByIdForUpdate(Long simulationId) {
        return simulationRepository.findByIdForUpdate(simulationId)
                .orElseThrow(SimulationNotFoundException::new);
    }

    private void validateSimulationOwner(Long userId, Simulation simulation) {
        if (!Objects.equals(simulation.getUser().getId(), userId)) {
            throw new ForbiddenException();
        }
    }

    private Position executeLimitOrder(
            Order order,
            Simulation simulation,
            Position currentPosition,
            LocalDateTime executedAt
    ) {
        releaseLockedBalance(order.getUser().getId(), order.getMargin());
        order.execute(order.getLimitPrice(), executedAt);
        log.info(
                "Limit order executed",
                kv("user_id", order.getUser().getId()),
                kv("simulation_id", simulation.getId()),
                kv("order_id", order.getId()),
                kv("executed_at", executedAt)
        );
        return executeOrder(simulation, order, currentPosition, true).currentPosition();
    }

    private OrderExecutionResult executeOrder(
            Simulation simulation,
            Order order,
            Position currentPosition,
            boolean reserveMargin
    ) {
        if (currentPosition == null) {
            return openNewPosition(simulation, order, reserveMargin);
        }
        return executeWithOpenPosition(currentPosition, simulation, order, reserveMargin);
    }

    private OrderExecutionResult openNewPosition(
            Simulation simulation,
            Order order,
            boolean reserveMargin
    ) {
        User user = simulation.getUser();
        Asset asset = simulation.getAsset();
        PositionSide positionSide = PositionSide.from(order.getSide());

        if (reserveMargin) {
            withdrawAvailableBalance(user.getId(), order.getMargin());
        }
        Position position = positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                positionSide,
                order.getQuantity(),
                order.getExecutedPrice(),
                order.getLeverage(),
                order.getMargin(),
                order.getExecutedAt()
        ));
        savePositionExecution(
                position,
                order,
                PositionExecutionAction.OPEN,
                order.getQuantity(),
                order.getMargin(),
                null
        );
        log.info(
                "Position opened",
                kv("user_id", user.getId()),
                kv("simulation_id", simulation.getId()),
                kv("order_id", order.getId()),
                kv("position_id", position.getId()),
                kv("side", positionSide)
        );

        return new OrderExecutionResult(position, MarketOrderResponse.of(order, position));
    }

    private OrderExecutionResult executeWithOpenPosition(
            Position position,
            Simulation simulation,
            Order order,
            boolean reserveMargin
    ) {
        if (position.isSameDirection(order.getSide())) {
            return increasePosition(position, simulation, order, reserveMargin);
        }
        return reduceOrReversePosition(position, simulation, order);
    }

    private OrderExecutionResult increasePosition(
            Position position,
            Simulation simulation,
            Order order,
            boolean reserveMargin
    ) {
        if (reserveMargin) {
            withdrawAvailableBalance(simulation.getUser().getId(), order.getMargin());
        }
        position.increase(order.getQuantity(), order.getExecutedPrice(), order.getLeverage(), order.getMargin());
        savePositionExecution(
                position,
                order,
                PositionExecutionAction.ADD,
                order.getQuantity(),
                order.getMargin(),
                null
        );
        log.info(
                "Position increased",
                kv("user_id", simulation.getUser().getId()),
                kv("simulation_id", simulation.getId()),
                kv("order_id", order.getId()),
                kv("position_id", position.getId())
        );

        return new OrderExecutionResult(position, MarketOrderResponse.of(order, position));
    }

    private OrderExecutionResult reduceOrReversePosition(
            Position position,
            Simulation simulation,
            Order order
    ) {
        User user = simulation.getUser();
        Asset asset = simulation.getAsset();

        BigDecimal currentPositionQuantity = position.getQuantity();
        PositionCloseResult closeResult = position.closeBy(
                order.getQuantity(),
                order.getExecutedPrice(),
                order.getExecutedAt()
        );
        savePositionExecution(
                position,
                order,
                closeResult.fullyClosed()
                        ? PositionExecutionAction.CLOSE
                        : PositionExecutionAction.REDUCE,
                closeResult.closedQuantity(),
                closeResult.closedMargin(),
                closeResult.realizedPnl()
        );
        depositAvailableBalance(user.getId(), closeResult.closedMargin().add(closeResult.realizedPnl()));

        if (order.getQuantity().compareTo(currentPositionQuantity) <= 0) {
            log.info(
                    "Position reduced",
                    kv("user_id", user.getId()),
                    kv("simulation_id", simulation.getId()),
                    kv("order_id", order.getId()),
                    kv("position_id", position.getId()),
                    kv("position_status", position.getStatus())
            );
            Position currentPosition = position.getStatus() == PositionStatus.OPEN ? position : null;
            return new OrderExecutionResult(
                    currentPosition,
                    MarketOrderResponse.of(order, position, closeResult)
            );
        }

        BigDecimal remainingQuantity = order.getQuantity().subtract(currentPositionQuantity)
                .setScale(QUANTITY_SCALE, RoundingMode.DOWN);
        BigDecimal remainingMargin = calculateMargin(remainingQuantity, order.getLeverage(), order.getExecutedPrice());
        if (remainingMargin.compareTo(BigDecimal.ZERO) <= 0) {
            return new OrderExecutionResult(null, MarketOrderResponse.of(order, position, closeResult));
        }
        withdrawAvailableBalance(user.getId(), remainingMargin);

        Position reversedPosition = positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                PositionSide.from(order.getSide()),
                remainingQuantity,
                order.getExecutedPrice(),
                order.getLeverage(),
                remainingMargin,
                order.getExecutedAt()
        ));
        savePositionExecution(
                reversedPosition,
                order,
                PositionExecutionAction.OPEN,
                remainingQuantity,
                remainingMargin,
                null
        );
        log.info(
                "Position reversed",
                kv("user_id", user.getId()),
                kv("simulation_id", simulation.getId()),
                kv("order_id", order.getId()),
                kv("closed_position_id", position.getId()),
                kv("opened_position_id", reversedPosition.getId())
        );

        return new OrderExecutionResult(
                reversedPosition,
                MarketOrderResponse.of(order, reversedPosition, closeResult)
        );
    }

    private void savePositionExecution(
            Position position,
            Order order,
            PositionExecutionAction action,
            BigDecimal quantity,
            BigDecimal margin,
            BigDecimal realizedPnl
    ) {
        positionExecutionRepository.save(PositionExecution.create(
                position,
                order,
                action,
                quantity,
                margin,
                realizedPnl
        ));
    }

    private record OrderExecutionResult(
            Position currentPosition,
            MarketOrderResponse response
    ) {
    }

    private OrderSide parseOrderSide(String side) {
        try {
            return OrderSide.valueOf(side.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new InvalidOrderRequestException("지원하지 않는 주문 방향입니다.");
        }
    }

    private void validateActiveSimulation(Simulation simulation) {
        if (!simulation.isActive()) {
            throw new SimulationAlreadyClosedException();
        }
    }

    private void validateMargin(BigDecimal margin) {
        if (margin == null || margin.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidOrderRequestException("증거금은 0보다 커야 합니다.");
        }
    }

    private void validateLeverage(Integer leverage) {
        if (leverage == null || !ALLOWED_LEVERAGES.contains(leverage)) {
            throw new InvalidOrderRequestException("지원하지 않는 레버리지입니다.");
        }
    }

    private void validateLimitPrice(BigDecimal limitPrice) {
        if (limitPrice == null || limitPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidOrderRequestException("지정가는 0보다 커야 합니다.");
        }
    }

    private void validatePendingLimitOrder(Order order) {
        if (!order.isPendingLimit()) {
            throw new InvalidOrderStateException("대기 중인 지정가 주문만 취소할 수 있습니다.");
        }
    }

    private void withdrawAvailableBalance(Long userId, BigDecimal amount) {
        if (accountRepository.withdrawAvailableBalance(userId, amount) == 0) {
            throw new InsufficientBalanceException();
        }
    }

    private void depositAvailableBalance(Long userId, BigDecimal amount) {
        if (accountRepository.depositAvailableBalance(userId, amount) == 0) {
            throw new AccountNotFoundException();
        }
    }

    private void lockAvailableBalance(Long userId, BigDecimal amount) {
        if (accountRepository.lockAvailableBalance(userId, amount) == 0) {
            throw new InsufficientBalanceException();
        }
    }

    private void releaseLockedBalance(Long userId, BigDecimal amount) {
        if (accountRepository.releaseLockedBalance(userId, amount) == 0) {
            throw new InsufficientLockedBalanceException();
        }
    }

    private BigDecimal calculateQuantity(BigDecimal margin, int leverage, BigDecimal executedPrice) {
        return margin.multiply(BigDecimal.valueOf(leverage))
                .divide(executedPrice, QUANTITY_SCALE, RoundingMode.DOWN);
    }

    private BigDecimal calculateMargin(BigDecimal quantity, int leverage, BigDecimal executedPrice) {
        return quantity.multiply(executedPrice)
                .divide(BigDecimal.valueOf(leverage), QUANTITY_SCALE, RoundingMode.HALF_UP);
    }

    private OrderSide oppositeSide(PositionSide positionSide) {
        if (positionSide == PositionSide.LONG) {
            return OrderSide.SELL;
        }
        return OrderSide.BUY;
    }

    private void validateOrderQuantity(BigDecimal quantity) {
        if (quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidOrderRequestException("주문 수량은 0보다 커야 합니다.");
        }
    }
}
