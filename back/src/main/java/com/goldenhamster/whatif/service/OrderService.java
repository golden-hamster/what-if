package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.order.request.MarketOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.response.MarketOrderResponse;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.AccountNotFoundException;
import com.goldenhamster.whatif.exception.CandleDataNotFoundException;
import com.goldenhamster.whatif.exception.InvalidOrderRequestException;
import com.goldenhamster.whatif.exception.OpenPositionAlreadyExistsException;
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
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(AccountNotFoundException::new);
        Asset asset = simulation.getAsset();
        validateNoOpenPosition(simulation.getId());

        Candle executionCandle = candleQueryService.findLatestCompletedCandleBefore(
                asset.getSymbol(),
                BASE_TIMEFRAME,
                simulation.getCurrentTime()
        ).orElseThrow(() -> new CandleDataNotFoundException("주문 체결에 사용할 캔들 데이터가 없습니다."));

        BigDecimal executedPrice = executionCandle.getClosePrice();
        BigDecimal quantity = calculateQuantity(request.margin(), request.leverage(), executedPrice);
        PositionSide positionSide = PositionSide.from(orderSide);
        User user = simulation.getUser();

        account.withdrawAvailableBalance(request.margin());
        Order order = orderRepository.save(Order.marketExecuted(
                user,
                asset,
                simulation,
                orderSide,
                quantity,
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
                quantity,
                executedPrice,
                request.leverage(),
                request.margin(),
                simulation.getCurrentTime()
        ));

        return MarketOrderResponse.of(order, position);
    }

    private OrderSide parseOrderSide(String side) {
        try {
            return OrderSide.valueOf(side.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new InvalidOrderRequestException("지원하지 않는 주문 방향입니다.");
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

    private void validateNoOpenPosition(Long simulationId) {
        if (positionRepository.existsBySimulationIdAndStatus(simulationId, PositionStatus.OPEN)) {
            throw new OpenPositionAlreadyExistsException();
        }
    }

    private BigDecimal calculateQuantity(BigDecimal margin, int leverage, BigDecimal executedPrice) {
        return margin.multiply(BigDecimal.valueOf(leverage))
                .divide(executedPrice, QUANTITY_SCALE, RoundingMode.DOWN);
    }
}
