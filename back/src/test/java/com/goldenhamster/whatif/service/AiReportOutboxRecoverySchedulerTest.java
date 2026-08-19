package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.support.TestTags;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportOutboxRecoverySchedulerTest {

    @Test
    void 남아있는_outbox를_가용_capacity_범위에서만_복구_실행기에_전달한다() {
        OutboxProperties properties = properties(1);
        AiReportCapacityGate gate = new AiReportCapacityGate(properties);
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        AiReportOutboxExecutionService executionService = mock(AiReportOutboxExecutionService.class);
        OutboxEventJob job = new OutboxEventJob(1L, OutboxEventType.AI_REPORT_REQUESTED, "{}", 1L);
        when(outboxEventService.hasProcessableEvents()).thenReturn(true);
        when(outboxEventService.claimProcessableEvents(1)).thenReturn(List.of(job));
        AiReportOutboxRecoveryScheduler scheduler = new AiReportOutboxRecoveryScheduler(
                gate,
                outboxEventService,
                executionService
        );

        scheduler.recover();

        verify(executionService).submitClaimed(any(OutboxEventJob.class), any());
        assertThat(gate.tryAcquire()).isEmpty();
    }

    @Test
    void 복구할_outbox가_없으면_확보한_capacity를_반환한다() {
        OutboxProperties properties = properties(1);
        AiReportCapacityGate gate = new AiReportCapacityGate(properties);
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        when(outboxEventService.hasProcessableEvents()).thenReturn(true);
        when(outboxEventService.claimProcessableEvents(1)).thenReturn(List.of());
        AiReportOutboxRecoveryScheduler scheduler = new AiReportOutboxRecoveryScheduler(
                gate,
                outboxEventService,
                mock(AiReportOutboxExecutionService.class)
        );

        scheduler.recover();

        assertThat(gate.tryAcquire()).isPresent();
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
