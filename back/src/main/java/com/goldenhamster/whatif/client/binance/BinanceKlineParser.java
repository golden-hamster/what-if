package com.goldenhamster.whatif.client.binance;

import com.goldenhamster.whatif.exception.candle.InvalidCandleDataException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Component;

@Component
public class BinanceKlineParser {

    private static final int COLUMN_COUNT = 12;
    private static final long MICROSECOND_THRESHOLD = 1_000_000_000_000_000L;
    private static final long MICROSECONDS_PER_SECOND = 1_000_000L;
    private static final long NANOS_PER_MICROSECOND = 1_000L;

    public BinanceKline parse(String row) {
        if (row == null || row.isBlank()) {
            throw new InvalidCandleDataException("캔들 데이터 row가 비어 있습니다.");
        }

        String[] columns = row.split(",", -1);
        if (columns.length != COLUMN_COUNT) {
            throw new InvalidCandleDataException("Binance kline row는 12개 column이어야 합니다.");
        }

        try {
            return new BinanceKline(
                    toUtcLocalDateTime(Long.parseLong(columns[0])),
                    new BigDecimal(columns[1]),
                    new BigDecimal(columns[2]),
                    new BigDecimal(columns[3]),
                    new BigDecimal(columns[4]),
                    new BigDecimal(columns[5]),
                    toUtcLocalDateTime(Long.parseLong(columns[6])),
                    new BigDecimal(columns[7])
            );
        } catch (NumberFormatException exception) {
            throw new InvalidCandleDataException("Binance kline row의 숫자 형식이 올바르지 않습니다.", exception);
        }
    }

    private LocalDateTime toUtcLocalDateTime(long timestamp) {
        Instant instant;
        if (timestamp >= MICROSECOND_THRESHOLD) {
            long epochSecond = timestamp / MICROSECONDS_PER_SECOND;
            long nanoAdjustment = (timestamp % MICROSECONDS_PER_SECOND) * NANOS_PER_MICROSECOND;
            instant = Instant.ofEpochSecond(epochSecond, nanoAdjustment);
        } else {
            instant = Instant.ofEpochMilli(timestamp);
        }

        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
