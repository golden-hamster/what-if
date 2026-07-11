package com.goldenhamster.whatif.dto.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.goldenhamster.whatif.entity.Candle;
import java.util.List;

public record AiReportMarketContext(
        String timeframe,
        @JsonProperty("candleRows")
        List<AiReportCandleContext> candles
) {

    public static AiReportMarketContext of(String timeframe, List<Candle> candles) {
        return new AiReportMarketContext(
                timeframe,
                candles.stream()
                        .map(AiReportCandleContext::from)
                        .toList()
        );
    }
}
