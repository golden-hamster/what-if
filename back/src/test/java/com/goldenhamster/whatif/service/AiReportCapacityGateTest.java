package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.support.TestTags;
import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportCapacityGateTest {

    @Test
    void 설정한_동시성만큼만_reservation을_발급한다() {
        AiReportCapacityGate gate = new AiReportCapacityGate(properties(1));

        AiReportCapacityGate.Reservation reservation = gate.tryAcquire().orElseThrow();

        assertThat(gate.tryAcquire()).isEmpty();
        reservation.release();
        assertThat(gate.tryAcquire()).isPresent();
    }

    @Test
    void reservation을_여러번_반환해도_permit은_한번만_복구된다() {
        AiReportCapacityGate gate = new AiReportCapacityGate(properties(1));
        AiReportCapacityGate.Reservation reservation = gate.tryAcquire().orElseThrow();

        reservation.release();
        reservation.release();

        assertThat(gate.tryAcquire()).isPresent();
        assertThat(gate.tryAcquire()).isEmpty();
    }

    private OutboxProperties properties(int maxInFlight) {
        return new OutboxProperties(
                true,
                maxInFlight,
                3,
                Duration.ofSeconds(5),
                Duration.ofMinutes(5),
                Duration.ofSeconds(1)
        );
    }
}
