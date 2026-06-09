package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SimulationStreamSessionTest {

    @Test
    void 세션_시작_직후에는_다음_candle을_공개하지_않는다() {
        SimulationStreamSession session = new SimulationStreamSession(1L, new SseEmitter(), 1_000L);

        assertThat(session.canAdvance(60_999L)).isFalse();
        assertThat(session.canAdvance(61_000L)).isTrue();
    }

    @Test
    void 배속에_따라_공개_간격을_줄인다() {
        SimulationStreamSession session = new SimulationStreamSession(1L, new SseEmitter(), 1_000L);

        session.changeSpeed(30);

        assertThat(session.canAdvance(2_999L)).isFalse();
        assertThat(session.canAdvance(3_000L)).isTrue();
    }

    @Test
    void candle_공개_완료_시점을_다음_진행_판단_기준으로_사용한다() {
        SimulationStreamSession session = new SimulationStreamSession(1L, new SseEmitter(), 1_000L);

        session.changeSpeed(5);
        session.markAdvanced(13_000L);

        assertThat(session.canAdvance(24_999L)).isFalse();
        assertThat(session.canAdvance(25_000L)).isTrue();
    }
}
