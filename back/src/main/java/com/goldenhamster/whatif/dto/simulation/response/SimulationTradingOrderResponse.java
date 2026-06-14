package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.OrderType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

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
        LocalDateTime cancelledAt
) {

    public static SimulationTradingOrderResponse from(Order order) {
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
                order.getExecutedAt(),
                order.getCancelledAt()
        );
    }
}
