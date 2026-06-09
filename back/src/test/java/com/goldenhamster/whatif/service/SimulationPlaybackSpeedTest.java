package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SimulationPlaybackSpeedTest {

    @ParameterizedTest
    @CsvSource({
            "1, 60000",
            "5, 12000",
            "10, 6000",
            "30, 2000"
    })
    void 배속별_다음_candle_공개_간격을_계산한다(int speed, long expectedIntervalMillis) {
        assertThat(SimulationPlaybackSpeed.intervalMillisOf(speed)).isEqualTo(expectedIntervalMillis);
    }
}
