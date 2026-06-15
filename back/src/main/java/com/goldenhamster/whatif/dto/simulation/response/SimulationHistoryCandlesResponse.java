package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Candle;
import java.util.ArrayList;
import java.util.List;

public record SimulationHistoryCandlesResponse(
        String timeframe,
        List<SimulationHistoryCandleResponse> candles
) {

    public static SimulationHistoryCandlesResponse of(String timeframe, List<Candle> candles) {
        List<SimulationHistoryCandleResponse> responses = new ArrayList<>();
        for (int i = 0; i < candles.size(); i++) {
            responses.add(SimulationHistoryCandleResponse.from(i + 1, candles.get(i)));
        }

        return new SimulationHistoryCandlesResponse(timeframe, responses);
    }
}
