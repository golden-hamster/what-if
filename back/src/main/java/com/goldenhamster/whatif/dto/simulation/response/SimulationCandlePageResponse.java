package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Candle;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record SimulationCandlePageResponse(
        Map<String, List<SimulationCandleResponse>> candlesByTimeframe,
        LocalDateTime nextCursor,
        boolean hasMore
) {

    public static SimulationCandlePageResponse of(
            LocalDateTime simulationStartTime,
            Map<String, List<Candle>> candlesByTimeframe,
            LocalDateTime nextCursor,
            boolean hasMore
    ) {
        return new SimulationCandlePageResponse(
                SimulationCandlesResponse.of(simulationStartTime, candlesByTimeframe).candlesByTimeframe(),
                nextCursor,
                hasMore
        );
    }
}
