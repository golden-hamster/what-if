package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.order.request.MarketOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.response.MarketOrderResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionCloseResult;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.AccountNotFoundException;
import com.goldenhamster.whatif.exception.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.InvalidOrderRequestException;
import com.goldenhamster.whatif.exception.OpenPositionNotFoundException;
import com.goldenhamster.whatif.exception.SimulationAlreadyClosedException;
import com.goldenhamster.whatif.exception.SimulationNotFoundException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    private final CandleQueryService candleQueryService;

    @Transactional
    public MarketOrderResponse createMarketOrder(Long userId, MarketOrderCreateRequest request) {
        OrderSide orderSide = parseOrderSide(request.side());
        validateMargin(request.margin());
        validateLeverage(request.leverage());

        Simulation simulation = simulationRepository.findByUserId(userId)
                .orElseThrow(SimulationNotFoundException::new);
        validateActiveSimulation(simulation);
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(AccountNotFoundException::new);
        Asset asset = simulation.getAsset();

        Candle executionCandle = candleQueryService.findLatestCompletedCandleBefore(
                asset.getSymbol(),
                BASE_TIMEFRAME,
                simulation.getCurrentTime()
        ).orElseThrow(() -> new CandleDataNotFoundException("주문 체결에 사용할 캔들 데이터가 없습니다."));

        BigDecimal executedPrice = executionCandle.getClosePrice();
        BigDecimal orderQuantity = calculateQuantity(request.margin(), request.leverage(), executedPrice);
        validateOrderQuantity(orderQuantity);
        return positionRepository.findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)
                .map(position -> executeWithOpenPosition(
                        position,
                        account,
                        simulation,
                        orderSide,
                        orderQuantity,
                        executedPrice,
                        request
                ))
                .orElseGet(() -> openNewPosition(
                        account,
                        simulation,
                        orderSide,
                        orderQuantity,
                        executedPrice,
                        request
                ));
    }

    @Transactional
    public MarketOrderResponse closeAllPosition(Long userId) {
        Simulation simulation = simulationRepository.findByUserId(userId)
                .orElseThrow(SimulationNotFoundException::new);
        validateActiveSimulation(simulation);
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(AccountNotFoundException::new);
        Position position = positionRepository.findBySimulationIdAndStatus(simulation.getId(), PositionStatus.OPEN)
                .orElseThrow(OpenPositionNotFoundException::new);
        Candle executionCandle = candleQueryService.findLatestCompletedCandleBefore(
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
        account.depositAvailableBalance(closeResult.closedMargin().add(closeResult.realizedPnl()));

        return MarketOrderResponse.of(order, position, closeResult);
    }

    private MarketOrderResponse openNewPosition(
            Account account,
            Simulation simulation,
            OrderSide orderSide,
            BigDecimal orderQuantity,
            BigDecimal executedPrice,
            MarketOrderCreateRequest request
    ) {
        User user = simulation.getUser();
        Asset asset = simulation.getAsset();
        PositionSide positionSide = PositionSide.from(orderSide);

        account.withdrawAvailableBalance(request.margin());
        Order order = orderRepository.save(Order.marketExecuted(
                user,
                asset,
                simulation,
                orderSide,
                orderQuantity,
                request.leverage(),
                executedPrice,
                request.margin(),
                simulation.getCurrentTime()
        ));
        Position position = positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                positionSide,
                orderQuantity,
                executedPrice,
                request.leverage(),
                request.margin(),
                simulation.getCurrentTime()
        ));

        return MarketOrderResponse.of(order, position);
    }

    private MarketOrderResponse executeWithOpenPosition(
            Position position,
            Account account,
            Simulation simulation,
            OrderSide orderSide,
            BigDecimal orderQuantity,
            BigDecimal executedPrice,
            MarketOrderCreateRequest request
    ) {
        if (position.isSameDirection(orderSide)) {
            return increasePosition(position, account, simulation, orderSide, orderQuantity, executedPrice, request);
        }
        return reduceOrReversePosition(position, account, simulation, orderSide, orderQuantity, executedPrice, request);
    }

    private MarketOrderResponse increasePosition(
            Position position,
            Account account,
            Simulation simulation,
            OrderSide orderSide,
            BigDecimal orderQuantity,
            BigDecimal executedPrice,
            MarketOrderCreateRequest request
    ) {
        User user = simulation.getUser();
        Asset asset = simulation.getAsset();

        account.withdrawAvailableBalance(request.margin());
        position.increase(orderQuantity, executedPrice, request.leverage(), request.margin());
        Order order = orderRepository.save(Order.marketExecuted(
                user,
                asset,
                simulation,
                orderSide,
                orderQuantity,
                request.leverage(),
                executedPrice,
                request.margin(),
                simulation.getCurrentTime()
        ));

        return MarketOrderResponse.of(order, position);
    }

    private MarketOrderResponse reduceOrReversePosition(
            Position position,
            Account account,
            Simulation simulation,
            OrderSide orderSide,
            BigDecimal orderQuantity,
            BigDecimal executedPrice,
            MarketOrderCreateRequest request
    ) {
        User user = simulation.getUser();
        Asset asset = simulation.getAsset();
        Order order = orderRepository.save(Order.marketExecuted(
                user,
                asset,
                simulation,
                orderSide,
                orderQuantity,
                request.leverage(),
                executedPrice,
                request.margin(),
                simulation.getCurrentTime()
        ));

        BigDecimal currentPositionQuantity = position.getQuantity();
        PositionCloseResult closeResult = position.closeBy(
                orderQuantity,
                executedPrice,
                simulation.getCurrentTime()
        );
        account.depositAvailableBalance(closeResult.closedMargin().add(closeResult.realizedPnl()));

        if (orderQuantity.compareTo(currentPositionQuantity) <= 0) {
            return MarketOrderResponse.of(order, position, closeResult);
        }

        BigDecimal remainingQuantity = orderQuantity.subtract(currentPositionQuantity)
                .setScale(QUANTITY_SCALE, RoundingMode.DOWN);
        BigDecimal remainingMargin = calculateMargin(remainingQuantity, request.leverage(), executedPrice);
        if (remainingMargin.compareTo(BigDecimal.ZERO) <= 0) {
            return MarketOrderResponse.of(order, position, closeResult);
        }
        account.withdrawAvailableBalance(remainingMargin);

        Position reversedPosition = positionRepository.save(Position.open(
                user,
                asset,
                simulation,
                PositionSide.from(orderSide),
                remainingQuantity,
                executedPrice,
                request.leverage(),
                remainingMargin,
                simulation.getCurrentTime()
        ));

        return MarketOrderResponse.of(order, reversedPosition, closeResult);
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
