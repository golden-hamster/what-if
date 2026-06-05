package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Candle;
import java.math.BigDecimal;

public record SimulationCandleResponse(
        int sequence,
        BigDecimal openPrice,
        BigDecimal highPrice,
        BigDecimal lowPrice,
        BigDecimal closePrice,
        BigDecimal volume
) {

    public static SimulationCandleResponse from(int sequence, Candle candle) {
        return new SimulationCandleResponse(
                sequence,
                candle.getOpenPrice(),
                candle.getHighPrice(),
                candle.getLowPrice(),
                candle.getClosePrice(),
                candle.getVolume()
        );
    }
}
