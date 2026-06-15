package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.SimulationStats;
import java.math.BigDecimal;

public record SimulationStatsResponse(
        Long simulationId,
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
        BigDecimal maxDrawdown,
        Long avgHoldingSeconds
) {

    public static SimulationStatsResponse from(SimulationStats stats) {
        return new SimulationStatsResponse(
                stats.getSimulation().getId(),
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
                stats.getMaxDrawdown(),
                stats.getAvgHoldingSeconds()
        );
    }
}
