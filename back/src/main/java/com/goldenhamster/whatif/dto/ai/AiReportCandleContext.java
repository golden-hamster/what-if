package com.goldenhamster.whatif.dto.ai;

import com.goldenhamster.whatif.entity.Candle;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AiReportCandleContext(
        LocalDateTime openTime,
        LocalDateTime closeTime,
        BigDecimal openPrice,
        BigDecimal highPrice,
        BigDecimal lowPrice,
        BigDecimal closePrice,
        BigDecimal volume,
        BigDecimal tradeAmount
) {

    public static AiReportCandleContext from(Candle candle) {
        return new AiReportCandleContext(
                candle.getOpenTime(),
                candle.getCloseTime(),
                candle.getOpenPrice(),
                candle.getHighPrice(),
                candle.getLowPrice(),
                candle.getClosePrice(),
                candle.getVolume(),
                candle.getTradeAmount()
        );
    }
}
