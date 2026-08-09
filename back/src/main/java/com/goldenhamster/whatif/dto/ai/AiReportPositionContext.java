package com.goldenhamster.whatif.dto.ai;

import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record AiReportPositionContext(
        int tradeNumber,
        PositionSide side,
        BigDecimal quantity,
        BigDecimal entryPrice,
        BigDecimal exitPrice,
        int leverage,
        BigDecimal margin,
        BigDecimal liquidationPrice,
        BigDecimal realizedPnl,
        BigDecimal profitRate,
        PositionStatus status,
        LocalDateTime openedAt,
        LocalDateTime closedAt,
        List<AiReportExecutionContext> executions,
        List<AiReportMarketContext> marketContexts
) {

    public static AiReportPositionContext of(
            int tradeNumber,
            Position position,
            List<AiReportExecutionContext> executions,
            List<AiReportMarketContext> marketContexts
    ) {
        return new AiReportPositionContext(
                tradeNumber,
                position.getSide(),
                position.getQuantity(),
                position.getEntryPrice(),
                position.getExitPrice(),
                position.getLeverage(),
                position.getMargin(),
                position.getLiquidationPrice(),
                position.getRealizedPnl(),
                position.getProfitRate(),
                position.getStatus(),
                position.getOpenedAt(),
                position.getClosedAt(),
                executions,
                marketContexts
        );
    }
}
