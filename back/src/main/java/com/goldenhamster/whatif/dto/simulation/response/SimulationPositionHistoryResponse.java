package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SimulationPositionHistoryResponse(
        Long positionId,
        PositionSide side,
        BigDecimal quantity,
        BigDecimal entryPrice,
        BigDecimal exitPrice,
        int leverage,
        BigDecimal margin,
        BigDecimal realizedPnl,
        BigDecimal profitRate,
        PositionStatus status,
        LocalDateTime openedAt,
        LocalDateTime closedAt
) {

    public static SimulationPositionHistoryResponse from(Position position) {
        return new SimulationPositionHistoryResponse(
                position.getId(),
                position.getSide(),
                position.getQuantity(),
                position.getEntryPrice(),
                position.getExitPrice(),
                position.getLeverage(),
                position.getMargin(),
                position.getRealizedPnl(),
                position.getProfitRate(),
                position.getStatus(),
                position.getOpenedAt(),
                position.getClosedAt()
        );
    }
}
