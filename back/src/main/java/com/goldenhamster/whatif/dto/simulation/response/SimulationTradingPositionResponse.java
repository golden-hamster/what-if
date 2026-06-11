package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import java.math.BigDecimal;

public record SimulationTradingPositionResponse(
        Long positionId,
        PositionSide side,
        BigDecimal quantity,
        BigDecimal entryPrice,
        BigDecimal liquidationPrice,
        BigDecimal margin,
        int leverage,
        PositionStatus status,
        BigDecimal unrealizedPnl,
        BigDecimal profitRate
) {

    public static SimulationTradingPositionResponse of(
            Position position,
            BigDecimal unrealizedPnl,
            BigDecimal profitRate
    ) {
        return new SimulationTradingPositionResponse(
                position.getId(),
                position.getSide(),
                position.getQuantity(),
                position.getEntryPrice(),
                position.getLiquidationPrice(),
                position.getMargin(),
                position.getLeverage(),
                position.getStatus(),
                unrealizedPnl,
                profitRate
        );
    }
}
