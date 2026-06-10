package com.goldenhamster.whatif.entity;

import java.math.BigDecimal;

public record PositionCloseResult(
        BigDecimal closedQuantity,
        BigDecimal closedMargin,
        BigDecimal realizedPnl,
        BigDecimal profitRate,
        boolean fullyClosed
) {
}
