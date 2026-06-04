package com.goldenhamster.whatif.client.binance;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BinanceKline(
        LocalDateTime openTime,
        BigDecimal openPrice,
        BigDecimal highPrice,
        BigDecimal lowPrice,
        BigDecimal closePrice,
        BigDecimal volume,
        LocalDateTime closeTime,
        BigDecimal quoteAssetVolume
) {
}
