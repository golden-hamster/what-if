package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goldenhamster.whatif.config.AsyncConfig;
import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEventType;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class AiReportOutboxDispatcherTest {

    private ThreadPoolTaskExecutor taskExecutor;

    @AfterEach
    void tearDown() {
        if (taskExecutor != null) {
            taskExecutor.shutdown();
        }
    }

    @Test
    void 실행_가능한_슬롯만큼만_일괄_선점한다() throws Exception {
        CountDownLatch jobsStarted = new CountDownLatch(2);
        CountDownLatch releaseJobs = new CountDownLatch(1);
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        AiReportOutboxProcessor processor = mock(AiReportOutboxProcessor.class);
        OutboxProperties properties = properties(2);
        when(outboxEventService.claimProcessableEvents(2))
                .thenReturn(List.of(job(1L), job(2L)));
        doAnswer(invocation -> {
            jobsStarted.countDown();
            releaseJobs.await(2, TimeUnit.SECONDS);
            return null;
        }).when(processor).process(any(OutboxEventJob.class));

        AiReportOutboxDispatcher dispatcher = initializeDispatcher(
                outboxEventService,
                processor,
                properties
        );
        dispatcher.dispatch();

        assertThat(jobsStarted.await(2, TimeUnit.SECONDS)).isTrue();
        dispatcher.dispatch();
        verify(outboxEventService).claimProcessableEvents(2);
        verify(outboxEventService, never()).claimProcessableEvents(1);
        releaseJobs.countDown();
    }

    @Test
    void 작업이_끝나_슬롯이_생기면_다음_poll에서_event를_선점한다() throws Exception {
        CountDownLatch firstJobStarted = new CountDownLatch(1);
        CountDownLatch releaseFirstJob = new CountDownLatch(1);
        CountDownLatch secondJobStarted = new CountDownLatch(1);
        AtomicInteger claimAttempt = new AtomicInteger();
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        AiReportOutboxProcessor processor = mock(AiReportOutboxProcessor.class);
        OutboxProperties properties = properties(1);
        when(outboxEventService.claimProcessableEvents(1)).thenAnswer(invocation -> {
            if (claimAttempt.getAndIncrement() == 0) {
                return List.of(job(1L));
            }
            return List.of(job(2L));
        });
        doAnswer(invocation -> {
            OutboxEventJob job = invocation.getArgument(0);
            if (job.eventId() == 1L) {
                firstJobStarted.countDown();
                releaseFirstJob.await(2, TimeUnit.SECONDS);
            } else {
                secondJobStarted.countDown();
            }
            return null;
        }).when(processor).process(any(OutboxEventJob.class));

        AiReportOutboxDispatcher dispatcher = initializeDispatcher(
                outboxEventService,
                processor,
                properties
        );
        dispatcher.dispatch();
        assertThat(firstJobStarted.await(2, TimeUnit.SECONDS)).isTrue();

        releaseFirstJob.countDown();
        pollUntil(dispatcher, secondJobStarted);

        assertThat(secondJobStarted.getCount()).isZero();
        verify(outboxEventService, atLeastOnce()).claimProcessableEvents(1);
    }

    @Test
    void 선점_transaction이_실패해도_슬롯을_반환한다() {
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        AiReportOutboxProcessor processor = mock(AiReportOutboxProcessor.class);
        OutboxProperties properties = properties(1);
        when(outboxEventService.claimProcessableEvents(1))
                .thenThrow(new IllegalStateException("temporary database error"))
                .thenReturn(List.of());

        AiReportOutboxDispatcher dispatcher = initializeDispatcher(
                outboxEventService,
                processor,
                properties
        );
        dispatcher.dispatch();
        dispatcher.dispatch();

        verify(outboxEventService, times(2)).claimProcessableEvents(1);
        verify(processor, never()).process(any(OutboxEventJob.class));
    }

    @Test
    void 작업_제출이_거절되면_선점을_반환한다() {
        OutboxEventService outboxEventService = mock(OutboxEventService.class);
        AiReportOutboxProcessor processor = mock(AiReportOutboxProcessor.class);
        ThreadPoolTaskExecutor rejectingExecutor = mock(ThreadPoolTaskExecutor.class);
        OutboxProperties properties = properties(1);
        OutboxEventJob job = job(1L);
        when(outboxEventService.claimProcessableEvents(1)).thenReturn(List.of(job));
        doThrow(new TaskRejectedException("executor is shutting down"))
                .when(rejectingExecutor)
                .execute(any(Runnable.class));
        AiReportOutboxDispatcher dispatcher = new AiReportOutboxDispatcher(
                outboxEventService,
                processor,
                rejectingExecutor,
                properties
        );

        dispatcher.dispatch();

        verify(outboxEventService).releaseClaim(job.eventId(), job.fencingToken());
        verify(processor, never()).process(any(OutboxEventJob.class));
    }

    private AiReportOutboxDispatcher initializeDispatcher(
            OutboxEventService outboxEventService,
            AiReportOutboxProcessor processor,
            OutboxProperties properties
    ) {
        taskExecutor = new AsyncConfig().aiReportTaskExecutor(properties);
        taskExecutor.initialize();
        return new AiReportOutboxDispatcher(
                outboxEventService,
                processor,
                taskExecutor,
                properties
        );
    }

    private void pollUntil(AiReportOutboxDispatcher dispatcher, CountDownLatch completed) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (completed.getCount() > 0 && System.nanoTime() < deadline) {
            dispatcher.dispatch();
            Thread.sleep(10);
        }
    }

    private OutboxProperties properties(int maxInFlight) {
        return new OutboxProperties(
                maxInFlight,
                3,
                Duration.ofSeconds(5),
                Duration.ofMinutes(5),
                Duration.ofSeconds(1)
        );
    }

    private OutboxEventJob job(Long eventId) {
        return new OutboxEventJob(
                eventId,
                OutboxEventType.AI_REPORT_REQUESTED,
                "{}",
                1L
        );
    }
}
