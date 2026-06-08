package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Candle;
import java.util.ArrayList;
import java.util.List;

public record SimulationStreamResponse(
        String timeframe,
        int speed,
        List<SimulationCandleResponse> candles
) {

    public static SimulationStreamResponse of(
            String timeframe,
            int speed,
            int firstSequence,
            List<Candle> candles
    ) {
        List<SimulationCandleResponse> responses = new ArrayList<>();
        for (int i = 0; i < candles.size(); i++) {
            responses.add(SimulationCandleResponse.from(firstSequence + i, candles.get(i)));
        }

        return new SimulationStreamResponse(timeframe, speed, responses);
    }
}
