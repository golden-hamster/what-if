package com.goldenhamster.whatif.dto.ai;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.goldenhamster.whatif.entity.Candle;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@JsonFormat(shape = JsonFormat.Shape.ARRAY)
@JsonPropertyOrder({
        "openTime",
        "closeTime",
        "openPrice",
        "highPrice",
        "lowPrice",
        "closePrice",
        "volume",
        "tradeAmount"
})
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

    private static final List<String> COLUMNS = List.of(
            "openTime",
            "closeTime",
            "openPrice",
            "highPrice",
            "lowPrice",
            "closePrice",
            "volume",
            "tradeAmount"
    );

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

    public static List<String> columns() {
        return COLUMNS;
    }
}
