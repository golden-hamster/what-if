package com.goldenhamster.whatif.dto.ai;

import com.goldenhamster.whatif.entity.SimulationStats;
import java.math.BigDecimal;

public record AiReportStatsContext(
        int tradeCount,
        int winCount,
        int loseCount,
        int longCount,
        int shortCount,
        int liquidationCount,
        int maxLeverage,
        BigDecimal avgLeverage,
        BigDecimal marketReturn,
        BigDecimal avgProfitRate,
        BigDecimal maxProfitRate,
        BigDecimal maxProfitAmount,
        BigDecimal maxLossRate,
        BigDecimal maxLossAmount,
        Long avgHoldingSeconds
) {

    public static AiReportStatsContext from(SimulationStats stats) {
        return new AiReportStatsContext(
                stats.getTradeCount(),
                stats.getWinCount(),
                stats.getLoseCount(),
                stats.getLongCount(),
                stats.getShortCount(),
                stats.getLiquidationCount(),
                stats.getMaxLeverage(),
                stats.getAvgLeverage(),
                stats.getMarketReturn(),
                stats.getAvgProfitRate(),
                stats.getMaxProfitRate(),
                stats.getMaxProfitAmount(),
                stats.getMaxLossRate(),
                stats.getMaxLossAmount(),
                stats.getAvgHoldingSeconds()
        );
    }
}
