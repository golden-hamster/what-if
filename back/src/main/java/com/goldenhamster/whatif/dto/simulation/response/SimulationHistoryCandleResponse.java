package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Candle;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SimulationHistoryCandleResponse(
        int sequence,
        LocalDateTime openTime,
        LocalDateTime closeTime,
        BigDecimal openPrice,
        BigDecimal highPrice,
        BigDecimal lowPrice,
        BigDecimal closePrice,
        BigDecimal volume
) {

    public static SimulationHistoryCandleResponse from(int sequence, Candle candle) {
        return new SimulationHistoryCandleResponse(
                sequence,
                candle.getOpenTime(),
                candle.getCloseTime(),
                candle.getOpenPrice(),
                candle.getHighPrice(),
                candle.getLowPrice(),
                candle.getClosePrice(),
                candle.getVolume()
        );
    }
}
