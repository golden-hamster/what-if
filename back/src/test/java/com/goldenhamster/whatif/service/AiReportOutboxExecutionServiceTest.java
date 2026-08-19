package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.support.TestTags;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.UNIT)
class AiReportOutboxExecutionServiceTest {

    @Test
    void 접수된_event를_선점해_실행하고_완료후_capacity를_반환한다() {
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        AiReportOutboxProcessor processor = mock(AiReportOutboxProcessor.class);
        OutboxProperties properties = properties(1);
        AiReportCapacityGate gate = new AiReportCapacityGate(properties);
        AiReportCapacityGate.Reservation reservation = gate.tryAcquire().orElseThrow();
        OutboxEventJob job = job(1L);
        when(outboxEventService.claimPendingEvent(1L)).thenReturn(Optional.of(job));
        ThreadPoolTaskExecutor executor = mock(ThreadPoolTaskExecutor.class);
        doAnswer(invocation -> {
            Runnable task = invocation.getArgument(0);
            task.run();
            return null;
        }).when(executor).execute(any(Runnable.class));
        AiReportOutboxExecutionService executionService = new AiReportOutboxExecutionService(
                outboxEventService,
                processor,
                executor
        );

        executionService.submitPending(1L, reservation);

        verify(processor).process(job);
        assertThat(gate.tryAcquire()).isPresent();
    }

    @Test
    void executor_제출이_거절되면_claim과_capacity를_반환한다() {
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        AiReportOutboxProcessor processor = mock(AiReportOutboxProcessor.class);
        ThreadPoolTaskExecutor rejectingExecutor = mock(ThreadPoolTaskExecutor.class);
        OutboxProperties properties = properties(1);
        AiReportCapacityGate gate = new AiReportCapacityGate(properties);
        AiReportCapacityGate.Reservation reservation = gate.tryAcquire().orElseThrow();
        OutboxEventJob job = job(1L);
        when(outboxEventService.claimPendingEvent(1L)).thenReturn(Optional.of(job));
        doThrow(new TaskRejectedException("executor is shutting down"))
                .when(rejectingExecutor)
                .execute(any(Runnable.class));
        AiReportOutboxExecutionService executionService = new AiReportOutboxExecutionService(
                outboxEventService,
                processor,
                rejectingExecutor
        );

        executionService.submitPending(1L, reservation);

        verify(outboxEventService, never()).claimPendingEvent(job.eventId());
        verify(outboxEventService, never()).releaseClaim(job.eventId(), job.fencingToken());
        verify(processor, never()).process(any());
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

    private OutboxEventJob job(Long eventId) {
        return new OutboxEventJob(eventId, OutboxEventType.AI_REPORT_REQUESTED, "{}", 1L);
    }
}
