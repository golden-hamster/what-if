package com.goldenhamster.whatif.dto.simulation.response;

import java.util.List;
import java.util.Map;

public record SimulationAdvanceResponse(
        Map<String, List<SimulationCandleResponse>> candlesByTimeframe,
        SimulationTradingResponse trading
) {

    public static SimulationAdvanceResponse of(
            SimulationCandlesResponse chartCandles,
            SimulationTradingResponse trading
    ) {
        return new SimulationAdvanceResponse(chartCandles.candlesByTimeframe(), trading);
    }
}
