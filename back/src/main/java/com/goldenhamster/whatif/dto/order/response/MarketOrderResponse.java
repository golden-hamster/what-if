package com.goldenhamster.whatif.dto.order.response;

import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import java.math.BigDecimal;

public record MarketOrderResponse(
        Long orderId,
        Long positionId,
        String assetSymbol,
        OrderSide side,
        PositionSide positionSide,
        BigDecimal quantity,
        int leverage,
        BigDecimal executedPrice,
        BigDecimal margin,
        BigDecimal liquidationPrice,
        OrderStatus orderStatus,
        PositionStatus positionStatus
) {

    public static MarketOrderResponse of(Order order, Position position) {
        return new MarketOrderResponse(
                order.getId(),
                position.getId(),
                order.getAsset().getSymbol(),
                order.getSide(),
                position.getSide(),
                order.getQuantity(),
                order.getLeverage(),
                order.getExecutedPrice(),
                order.getMargin(),
                position.getLiquidationPrice(),
                order.getStatus(),
                position.getStatus()
        );
    }
}
