package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.config.AsyncConfig;
import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.dto.outbox.AiSummaryRequestedPayload;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.exception.ai.AiSummaryGenerationInProgressException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AiSummaryOutboxProcessor {

    private static final String EXECUTION_REJECTED_REASON = "Outbox worker가 종료 중이어서 작업 실행을 연기합니다.";

    private final OutboxEventService outboxEventService;
    private final AiSummaryGenerateService aiSummaryGenerateService;
    private final ObjectMapper objectMapper;
    private final Executor taskExecutor;
    private final OutboxProperties outboxProperties;
    private final Semaphore executionSlots;
    private final AtomicInteger activeTaskCount = new AtomicInteger();

    public AiSummaryOutboxProcessor(
            OutboxEventService outboxEventService,
            AiSummaryGenerateService aiSummaryGenerateService,
            ObjectMapper objectMapper,
            @Qualifier(AsyncConfig.AI_SUMMARY_TASK_EXECUTOR) Executor taskExecutor,
            OutboxProperties outboxProperties
    ) {
        this.outboxEventService = outboxEventService;
        this.aiSummaryGenerateService = aiSummaryGenerateService;
        this.objectMapper = objectMapper;
        this.taskExecutor = taskExecutor;
        this.outboxProperties = outboxProperties;
        this.executionSlots = new Semaphore(outboxProperties.workerConcurrency());
    }

    public void processAvailableEvents() {
        int reservedSlotCount = reserveAvailableSlots();
        if (reservedSlotCount == 0) {
            return;
        }

        List<OutboxEventJob> jobs;
        try {
            jobs = outboxEventService.claimProcessableEvents(reservedSlotCount);
        } catch (RuntimeException exception) {
            executionSlots.release(reservedSlotCount);
            throw exception;
        }

        releaseUnusedSlots(reservedSlotCount, jobs.size());
        if (jobs.isEmpty()) {
            return;
        }
        log.info(
                "Outbox batch dispatched",
                kv("event", "outbox_batch_dispatched"),
                kv("reserved_count", reservedSlotCount),
                kv("claimed_count", jobs.size()),
                kv("worker_concurrency", outboxProperties.workerConcurrency()),
                kv("in_flight_count", inFlightTaskCount()),
                kv("available_slots", executionSlots.availablePermits())
        );
        jobs.forEach(this::dispatch);
    }

    private int reserveAvailableSlots() {
        int reservationLimit = Math.min(
                outboxProperties.batchSize(),
                outboxProperties.workerConcurrency()
        );
        int reservedSlotCount = 0;
        while (reservedSlotCount < reservationLimit && executionSlots.tryAcquire()) {
            reservedSlotCount++;
        }
        return reservedSlotCount;
    }

    private void releaseUnusedSlots(int reservedSlotCount, int claimedJobCount) {
        int unusedSlotCount = reservedSlotCount - claimedJobCount;
        if (unusedSlotCount > 0) {
            executionSlots.release(unusedSlotCount);
        }
    }

    private void dispatch(OutboxEventJob job) {
        try {
            taskExecutor.execute(() -> execute(job));
        } catch (RejectedExecutionException exception) {
            executionSlots.release();
            postponeRejectedJob(job, exception);
        }
    }

    private void postponeRejectedJob(OutboxEventJob job, RejectedExecutionException rejection) {
        log.warn(
                "Outbox event dispatch rejected",
                kv("event", "outbox_event_dispatch_rejected"),
                kv("outbox_event_id", job.eventId()),
                kv("event_type", job.eventType()),
                kv("fencing_token", job.fencingToken()),
                rejection
        );
        try {
            outboxEventService.postpone(job.eventId(), job.fencingToken(), EXECUTION_REJECTED_REASON);
        } catch (RuntimeException compensationFailure) {
            log.error(
                    "Rejected Outbox event compensation failed",
                    kv("event", "outbox_event_rejection_compensation_failed"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken()),
                    compensationFailure
            );
        }
    }

    private void execute(OutboxEventJob job) {
        int activeCount = activeTaskCount.incrementAndGet();
        try {
            long claimToStartMillis = Math.max(
                    0L,
                    Duration.between(job.processingStartedAt(), LocalDateTime.now()).toMillis()
            );
            log.info(
                    "Outbox event execution started",
                    kv("event", "outbox_event_execution_started"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken()),
                    kv("active_task_count", activeCount),
                    kv("claim_to_start_ms", claimToStartMillis)
            );
            process(job);
        } catch (RuntimeException exception) {
            log.error(
                    "Outbox event execution escaped error handling",
                    kv("event", "outbox_event_execution_unhandled_failure"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken()),
                    exception
            );
        } finally {
            int remainingActiveCount = activeTaskCount.decrementAndGet();
            executionSlots.release();
            log.info(
                    "Outbox event execution finished",
                    kv("event", "outbox_event_execution_finished"),
                    kv("outbox_event_id", job.eventId()),
                    kv("event_type", job.eventType()),
                    kv("fencing_token", job.fencingToken()),
                    kv("active_task_count", remainingActiveCount),
                    kv("in_flight_count", inFlightTaskCount())
            );
        }
    }

    private int inFlightTaskCount() {
        return outboxProperties.workerConcurrency() - executionSlots.availablePermits();
    }

    private void process(OutboxEventJob job) {
        if (job.eventType() != OutboxEventType.AI_SUMMARY_REQUESTED) {
            outboxEventService.failOrRetry(
                    job.eventId(),
                    job.fencingToken(),
                    "지원하지 않는 Outbox event type입니다.",
                    false
            );
            return;
        }

        try {
            AiSummaryRequestedPayload payload = readPayload(job.payload());
            aiSummaryGenerateService.generateSummaryFromOutbox(
                    job.eventId(),
                    job.fencingToken(),
                    payload.userId(),
                    payload.simulationId(),
                    job.canRestartPendingSummary()
            );
        } catch (AiSummaryGenerationInProgressException exception) {
            outboxEventService.postpone(job.eventId(), job.fencingToken(), exception.getMessage());
        } catch (JsonProcessingException exception) {
            outboxEventService.failOrRetry(
                    job.eventId(),
                    job.fencingToken(),
                    "Outbox event payload 역직렬화에 실패했습니다.",
                    false
            );
        }
    }

    private AiSummaryRequestedPayload readPayload(String payload) throws JsonProcessingException {
        return objectMapper.readValue(payload, AiSummaryRequestedPayload.class);
    }
}
