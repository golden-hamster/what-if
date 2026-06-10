package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.entity.Candle;
import java.time.LocalDateTime;
import java.util.List;

public record SimulationTickResult(
        String timeframe,
        int speed,
        int firstSequence,
        List<Candle> candles,
        LocalDateTime checkpointTime
) {

    public SimulationTickResult {
        candles = List.copyOf(candles);
    }
}
