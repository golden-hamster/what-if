package com.goldenhamster.whatif.client.binance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.exception.candle.InvalidCandleDataException;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class BinanceKlineParserTest {

    private final BinanceKlineParser parser = new BinanceKlineParser();

    @Test
    void millisecond_timestamp_row를_UTC_LocalDateTime으로_변환한다() {
        BinanceKline kline = parser.parse(
                "1502942400000,4261.48000000,4261.48000000,4261.48000000,4261.48000000,"
                        + "1.77518300,1502942459999,7564.90685084,3,0.07518300,320.39085084,7960.54017996"
        );

        assertThat(kline.openTime()).isEqualTo(LocalDateTime.of(2017, 8, 17, 4, 0));
        assertThat(kline.closeTime()).isEqualTo(LocalDateTime.of(2017, 8, 17, 4, 0, 59, 999_000_000));
        assertThat(kline.openPrice()).isEqualByComparingTo(new BigDecimal("4261.48000000"));
        assertThat(kline.highPrice()).isEqualByComparingTo(new BigDecimal("4261.48000000"));
        assertThat(kline.lowPrice()).isEqualByComparingTo(new BigDecimal("4261.48000000"));
        assertThat(kline.closePrice()).isEqualByComparingTo(new BigDecimal("4261.48000000"));
        assertThat(kline.volume()).isEqualByComparingTo(new BigDecimal("1.77518300"));
        assertThat(kline.quoteAssetVolume()).isEqualByComparingTo(new BigDecimal("7564.90685084"));
    }

    @Test
    void microsecond_timestamp_row를_UTC_LocalDateTime으로_변환한다() {
        BinanceKline kline = parser.parse(
                "1777593600000000,76346.58000000,76396.19000000,76320.42000000,76381.58000000,"
                        + "112.20956000,1777593659999999,8569201.01024460,3567,99.33187000,7585834.62020410,0"
        );

        assertThat(kline.openTime()).isEqualTo(LocalDateTime.of(2026, 5, 1, 0, 0));
        assertThat(kline.closeTime()).isEqualTo(LocalDateTime.of(2026, 5, 1, 0, 0, 59, 999_999_000));
        assertThat(kline.openPrice()).isEqualByComparingTo(new BigDecimal("76346.58000000"));
        assertThat(kline.highPrice()).isEqualByComparingTo(new BigDecimal("76396.19000000"));
        assertThat(kline.lowPrice()).isEqualByComparingTo(new BigDecimal("76320.42000000"));
        assertThat(kline.closePrice()).isEqualByComparingTo(new BigDecimal("76381.58000000"));
        assertThat(kline.volume()).isEqualByComparingTo(new BigDecimal("112.20956000"));
        assertThat(kline.quoteAssetVolume()).isEqualByComparingTo(new BigDecimal("8569201.01024460"));
    }

    @Test
    void column_수가_12개가_아니면_실패한다() {
        assertThatThrownBy(() -> parser.parse("1502942400000,4261.48000000"))
                .isInstanceOf(InvalidCandleDataException.class);
    }
}
