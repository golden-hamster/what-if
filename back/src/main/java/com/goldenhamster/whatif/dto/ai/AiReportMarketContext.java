package com.goldenhamster.whatif.dto.ai;

import com.goldenhamster.whatif.entity.Candle;
import java.util.List;

public record AiReportMarketContext(
        String timeframe,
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
