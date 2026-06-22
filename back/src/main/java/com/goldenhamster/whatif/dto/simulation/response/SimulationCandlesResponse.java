package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Candle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record SimulationCandlesResponse(
        Map<String, List<SimulationCandleResponse>> candlesByTimeframe
) {

    public static SimulationCandlesResponse of(Map<String, List<Candle>> candlesByTimeframe) {
        Map<String, List<SimulationCandleResponse>> responsesByTimeframe = new LinkedHashMap<>();
        candlesByTimeframe.forEach((timeframe, candles) -> responsesByTimeframe.put(
                timeframe,
                toResponses(candles)
        ));

        return new SimulationCandlesResponse(responsesByTimeframe);
    }

    private static List<SimulationCandleResponse> toResponses(List<Candle> candles) {
        List<SimulationCandleResponse> responses = new ArrayList<>();
        for (int i = 0; i < candles.size(); i++) {
            responses.add(SimulationCandleResponse.from(i + 1, candles.get(i)));
        }
        return responses;
    }
}
