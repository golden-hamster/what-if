package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SimulationStreamSessionTest {

    @Test
    void 다음_candle_openTime에_도달하기_전에는_공개하지_않는다() {
        LocalDateTime currentTime = time(0);
        SimulationStreamSession session = new SimulationStreamSession(
                1L,
                new SseEmitter(),
                currentTime,
                Optional.of(time(10)),
                1_000L
        );

        assertThat(session.canSendNextCandle(60_999L)).isFalse();
        assertThat(session.canSendNextCandle(600_999L)).isFalse();
        assertThat(session.canSendNextCandle(601_000L)).isTrue();
    }

    @Test
    void 배속에_따라_게임_시간이_더_빠르게_흐른다() {
        SimulationStreamSession session = new SimulationStreamSession(
                1L,
                new SseEmitter(),
                time(0),
                Optional.of(time(1)),
                1_000L
        );

        session.changeSpeed(30, 1_000L);

        assertThat(session.canSendNextCandle(2_999L)).isFalse();
        assertThat(session.canSendNextCandle(3_000L)).isTrue();
    }

    @Test
    void 배속_변경_시점의_게임_시간을_새_기준으로_사용한다() {
        SimulationStreamSession session = new SimulationStreamSession(
                1L,
                new SseEmitter(),
                time(0),
                Optional.of(time(1)),
                1_000L
        );

        session.changeSpeed(30, 31_000L);

        assertThat(session.canSendNextCandle(31_999L)).isFalse();
        assertThat(session.canSendNextCandle(32_000L)).isTrue();
    }

    @Test
    void candle_공개_후에는_다음_candle_openTime을_다시_기준으로_사용한다() {
        SimulationStreamSession session = new SimulationStreamSession(
                1L,
                new SseEmitter(),
                time(0),
                Optional.of(time(1)),
                1_000L
        );

        assertThat(session.canSendNextCandle(61_000L)).isTrue();

        session.updateNextCandleAvailableTime(Optional.of(time(2)));

        assertThat(session.canSendNextCandle(61_999L)).isFalse();
        assertThat(session.canSendNextCandle(121_000L)).isTrue();
    }

    @Test
    void 다음_candle이_없으면_공개하지_않는다() {
        SimulationStreamSession session = new SimulationStreamSession(
                1L,
                new SseEmitter(),
                time(0),
                Optional.empty(),
                1_000L
        );

        assertThat(session.canSendNextCandle(1_000_000L)).isFalse();
    }

    private LocalDateTime time(int minute) {
        return LocalDateTime.of(2021, 1, 1, 0, minute);
    }
}
