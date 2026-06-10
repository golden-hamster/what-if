package com.goldenhamster.whatif.dto.order.response;

import com.goldenhamster.whatif.entity.Order;
import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.OrderStatus;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionCloseResult;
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
        BigDecimal realizedPnl,
        BigDecimal profitRate,
        BigDecimal remainingQuantity,
        BigDecimal remainingMargin,
        OrderStatus orderStatus,
        PositionStatus positionStatus
) {

    public static MarketOrderResponse of(Order order, Position position) {
        return of(order, position, null);
    }

    public static MarketOrderResponse of(Order order, Position position, PositionCloseResult closeResult) {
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
                liquidationPrice(position),
                realizedPnl(closeResult),
                profitRate(closeResult),
                remainingQuantity(position),
                remainingMargin(position),
                order.getStatus(),
                position.getStatus()
        );
    }

    private static BigDecimal liquidationPrice(Position position) {
        if (position.getStatus() == PositionStatus.OPEN) {
            return position.getLiquidationPrice();
        }
        return null;
    }

    private static BigDecimal realizedPnl(PositionCloseResult closeResult) {
        if (closeResult == null) {
            return null;
        }
        return closeResult.realizedPnl();
    }

    private static BigDecimal profitRate(PositionCloseResult closeResult) {
        if (closeResult == null) {
            return null;
        }
        return closeResult.profitRate();
    }

    private static BigDecimal remainingQuantity(Position position) {
        if (position.getStatus() == PositionStatus.OPEN) {
            return position.getQuantity();
        }
        return BigDecimal.ZERO;
    }

    private static BigDecimal remainingMargin(Position position) {
        if (position.getStatus() == PositionStatus.OPEN) {
            return position.getMargin();
        }
        return BigDecimal.ZERO;
    }
}
