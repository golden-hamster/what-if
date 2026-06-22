package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.OrderType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

public record SimulationTradingOrderResponse(
        Long orderId,
        OrderType orderType,
        OrderSide side,
        BigDecimal quantity,
        int leverage,
        BigDecimal limitPrice,
        BigDecimal executedPrice,
        BigDecimal margin,
        OrderStatus status,
        LocalDateTime executedAt,
        Long executedSequence,
        LocalDateTime cancelledAt
) {

    public static SimulationTradingOrderResponse from(Order order) {
        LocalDateTime executedAt = order.getExecutedAt();
        return new SimulationTradingOrderResponse(
                order.getId(),
                order.getOrderType(),
                order.getSide(),
                order.getQuantity(),
                order.getLeverage(),
                order.getLimitPrice(),
                order.getExecutedPrice(),
                order.getMargin(),
                order.getStatus(),
                executedAt,
                calculateExecutedSequence(order, executedAt),
                order.getCancelledAt()
        );
    }

    private static Long calculateExecutedSequence(Order order, LocalDateTime executedAt) {
        if (executedAt == null) {
            return null;
        }

        return ChronoUnit.MINUTES.between(order.getSimulation().getStartTime(), executedAt);
    }
}
