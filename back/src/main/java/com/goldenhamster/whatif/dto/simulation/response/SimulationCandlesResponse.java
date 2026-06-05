package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Candle;
import java.util.ArrayList;
import java.util.List;

public record SimulationCandlesResponse(
        String timeframe,
        List<SimulationCandleResponse> candles
) {

    public static SimulationCandlesResponse of(String timeframe, List<Candle> candles) {
        List<SimulationCandleResponse> responses = new ArrayList<>();
        for (int i = 0; i < candles.size(); i++) {
            responses.add(SimulationCandleResponse.from(i + 1, candles.get(i)));
        }

        return new SimulationCandlesResponse(timeframe, responses);
    }
}
