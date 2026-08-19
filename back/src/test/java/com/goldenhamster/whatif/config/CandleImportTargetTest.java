package com.goldenhamster.whatif.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.exception.candle.InvalidCandleDataException;
import com.goldenhamster.whatif.support.TestTags;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class CandleImportTargetTest {

    @Test
    void dataPath에서_sourceSymbol_assetSymbol_timeframe을_추론한다() {
        CandleImportTarget target = CandleImportTarget.from(Path.of("../data/binance/spot/monthly/klines/BTCUSDT/1m"));

        assertThat(target.sourceSymbol()).isEqualTo("BTCUSDT");
        assertThat(target.assetSymbol()).isEqualTo("BTC");
        assertThat(target.assetName()).isEqualTo("BTC");
        assertThat(target.timeframe()).isEqualTo("1m");
    }

    @Test
    void 다른_USDT_종목도_dataPath에서_추론한다() {
        CandleImportTarget target = CandleImportTarget.from(Path.of("../data/binance/spot/monthly/klines/ETHUSDT/5m"));

        assertThat(target.sourceSymbol()).isEqualTo("ETHUSDT");
        assertThat(target.assetSymbol()).isEqualTo("ETH");
        assertThat(target.timeframe()).isEqualTo("5m");
    }

    @Test
    void dataPath가_없으면_예외가_발생한다() {
        assertThatThrownBy(() -> CandleImportTarget.from(null))
                .isInstanceOf(InvalidCandleDataException.class);
    }

    @Test
    void USDT_페어가_아니면_예외가_발생한다() {
        assertThatThrownBy(() -> CandleImportTarget.from(Path.of("../data/binance/spot/monthly/klines/BTCBUSD/1m")))
                .isInstanceOf(InvalidCandleDataException.class);
    }
}
