package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Candle;
import java.util.ArrayList;
import java.util.List;

public record SimulationAdvanceResponse(
        String timeframe,
        List<SimulationCandleResponse> candles,
        SimulationTradingResponse trading
) {

    public static SimulationAdvanceResponse of(
            String timeframe,
            int firstSequence,
            List<Candle> candles,
            SimulationTradingResponse trading
    ) {
        List<SimulationCandleResponse> responses = new ArrayList<>();
        for (int i = 0; i < candles.size(); i++) {
            responses.add(SimulationCandleResponse.from(firstSequence + i, candles.get(i)));
        }

        return new SimulationAdvanceResponse(timeframe, responses, trading);
    }
}
