package com.goldenhamster.whatif.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.service.AiReportCapacityGate;
import com.goldenhamster.whatif.service.AiReportOutboxExecutionService;
import com.goldenhamster.whatif.support.TestTags;
import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportOutboxEventHandlerTest {

    @Test
    void commit된_event는_outbox_실행기에_전달한다() {
        OutboxProperties properties = properties(true);
        AiReportCapacityGate gate = new AiReportCapacityGate(properties);
        AiReportCapacityGate.Reservation reservation = gate.tryAcquire().orElseThrow();
        AiReportOutboxExecutionService executionService = mock(AiReportOutboxExecutionService.class);
        AiReportOutboxEventHandler handler = new AiReportOutboxEventHandler(executionService, properties);

        handler.handleCommitted(new AiReportOutboxCreatedEvent(1L, reservation));

        verify(executionService).submitPending(1L, reservation);
    }

    @Test
    void rollback된_event는_확보한_capacity를_반환한다() {
        OutboxProperties properties = properties(true);
        AiReportCapacityGate gate = new AiReportCapacityGate(properties);
        AiReportCapacityGate.Reservation reservation = gate.tryAcquire().orElseThrow();
        AiReportOutboxEventHandler handler = new AiReportOutboxEventHandler(
                mock(AiReportOutboxExecutionService.class),
                properties
        );

        handler.handleRolledBack(new AiReportOutboxCreatedEvent(1L, reservation));

        assertThat(gate.tryAcquire()).isPresent();
    }

    @Test
    void worker가_비활성화되면_commit된_event를_실행하지_않고_capacity를_반환한다() {
        OutboxProperties properties = properties(false);
        AiReportCapacityGate gate = new AiReportCapacityGate(properties);
        AiReportCapacityGate.Reservation reservation = gate.tryAcquire().orElseThrow();
        AiReportOutboxExecutionService executionService = mock(AiReportOutboxExecutionService.class);
        AiReportOutboxEventHandler handler = new AiReportOutboxEventHandler(executionService, properties);

        handler.handleCommitted(new AiReportOutboxCreatedEvent(1L, reservation));

        verify(executionService, never()).submitPending(1L, reservation);
        assertThat(gate.tryAcquire()).isPresent();
    }

    private OutboxProperties properties(boolean workerEnabled) {
        return new OutboxProperties(
                workerEnabled,
                1,
                3,
                Duration.ofSeconds(5),
                Duration.ofMinutes(5),
                Duration.ofSeconds(1)
        );
    }
}
