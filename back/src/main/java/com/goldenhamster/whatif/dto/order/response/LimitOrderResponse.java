package com.goldenhamster.whatif.dto.order.response;

import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record LimitOrderResponse(
        Long orderId,
        String assetSymbol,
        OrderSide side,
        BigDecimal quantity,
        int leverage,
        BigDecimal limitPrice,
        BigDecimal margin,
        OrderStatus orderStatus,
        LocalDateTime executedAt,
        LocalDateTime cancelledAt
) {

    public static LimitOrderResponse from(Order order) {
        return new LimitOrderResponse(
                order.getId(),
                order.getAsset().getSymbol(),
                order.getSide(),
                order.getQuantity(),
                order.getLeverage(),
                order.getLimitPrice(),
                order.getMargin(),
                order.getStatus(),
                order.getExecutedAt(),
                order.getCancelledAt()
        );
    }
}
