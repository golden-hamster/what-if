package com.goldenhamster.whatif.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.support.TestTags;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class CandleImportPropertiesTest {

    @Test
    void 명시한_설정값을_사용한다() {
        Path dataPath = Path.of("../data/binance/spot/monthly/klines/ETHUSDT/5m");
        CandleImportProperties properties = new CandleImportProperties(true, dataPath);

        assertThat(properties.enabled()).isTrue();
        assertThat(properties.dataPath()).isEqualTo(dataPath);
    }
}
