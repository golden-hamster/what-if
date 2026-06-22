package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Candle;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record SimulationCandlesResponse(
        Map<String, List<SimulationCandleResponse>> candlesByTimeframe
) {

    public static SimulationCandlesResponse of(
            LocalDateTime simulationStartTime,
            Map<String, List<Candle>> candlesByTimeframe
    ) {
        Map<String, List<SimulationCandleResponse>> responsesByTimeframe = new LinkedHashMap<>();
        candlesByTimeframe.forEach((timeframe, candles) -> responsesByTimeframe.put(
                timeframe,
                toResponses(simulationStartTime, timeframe, candles)
        ));

        return new SimulationCandlesResponse(responsesByTimeframe);
    }

    private static List<SimulationCandleResponse> toResponses(
            LocalDateTime simulationStartTime,
            String timeframe,
            List<Candle> candles
    ) {
        List<SimulationCandleResponse> responses = new ArrayList<>();
        for (int i = 0; i < candles.size(); i++) {
            Candle candle = candles.get(i);
            responses.add(SimulationCandleResponse.from(
                    i + 1,
                    calculateStartSequence(simulationStartTime, candle),
                    calculateEndSequence(simulationStartTime, timeframe, candle),
                    candle
            ));
        }
        return responses;
    }

    private static long calculateStartSequence(LocalDateTime simulationStartTime, Candle candle) {
        return ChronoUnit.MINUTES.between(simulationStartTime, candle.getOpenTime()) + 1;
    }

    private static long calculateEndSequence(LocalDateTime simulationStartTime, String timeframe, Candle candle) {
        return ChronoUnit.MINUTES.between(
                simulationStartTime,
                candle.getOpenTime().plusMinutes(minutesOf(timeframe))
        );
    }

    private static long minutesOf(String timeframe) {
        return switch (timeframe) {
            case "5m" -> 5L;
            case "15m" -> 15L;
            case "30m" -> 30L;
            case "1h" -> 60L;
            case "6h" -> 360L;
            case "1d" -> 1_440L;
            default -> 1L;
        };
    }
}
