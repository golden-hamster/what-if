package com.goldenhamster.whatif.dto.ai;

import com.goldenhamster.whatif.entity.OrderSide;
import com.goldenhamster.whatif.entity.OrderType;
import com.goldenhamster.whatif.entity.PositionExecution;
import com.goldenhamster.whatif.entity.PositionExecutionAction;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AiReportExecutionContext(
        PositionExecutionAction action,
        OrderType orderType,
        OrderSide side,
        BigDecimal quantity,
        BigDecimal executedPrice,
        BigDecimal margin,
        int leverage,
        LocalDateTime executedAt,
        BigDecimal realizedPnl
) {

    public static AiReportExecutionContext from(PositionExecution execution) {
        return new AiReportExecutionContext(
                execution.getAction(),
                execution.getOrder().getOrderType(),
                execution.getOrder().getSide(),
                execution.getQuantity(),
                execution.getOrder().getExecutedPrice(),
                execution.getMargin(),
                execution.getOrder().getLeverage(),
                execution.getOrder().getExecutedAt(),
                execution.getRealizedPnl()
        );
    }
}
