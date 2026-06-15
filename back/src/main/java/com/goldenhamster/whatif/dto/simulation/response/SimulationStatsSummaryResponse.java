package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.SimulationStats;
import java.math.BigDecimal;

public record SimulationStatsSummaryResponse(
        int tradeCount,
        int winCount,
        int loseCount,
        int liquidationCount,
        BigDecimal avgLeverage,
        BigDecimal marketReturn,
        BigDecimal maxProfitAmount,
        BigDecimal maxLossAmount
) {

    public static SimulationStatsSummaryResponse from(SimulationStats stats) {
        if (stats == null) {
            return null;
        }

        return new SimulationStatsSummaryResponse(
                stats.getTradeCount(),
                stats.getWinCount(),
                stats.getLoseCount(),
                stats.getLiquidationCount(),
                stats.getAvgLeverage(),
                stats.getMarketReturn(),
                stats.getMaxProfitAmount(),
                stats.getMaxLossAmount()
        );
    }
}
