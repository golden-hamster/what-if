package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.config.AsyncConfig;
import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import java.util.List;
import java.util.concurrent.Semaphore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "outbox", name = "worker-enabled", havingValue = "true", matchIfMissing = true)
public class AiReportOutboxDispatcher {

    private final OutboxEventService outboxEventService;
    private final AiReportOutboxProcessor processor;
    private final ThreadPoolTaskExecutor taskExecutor;
    private final OutboxProperties properties;
    private final Semaphore executionSlots;

    public AiReportOutboxDispatcher(
            OutboxEventService outboxEventService,
            AiReportOutboxProcessor processor,
            @Qualifier(AsyncConfig.AI_REPORT_TASK_EXECUTOR) ThreadPoolTaskExecutor taskExecutor,
            OutboxProperties properties
    ) {
        this.outboxEventService = outboxEventService;
        this.processor = processor;
        this.taskExecutor = taskExecutor;
        this.properties = properties;
        this.executionSlots = new Semaphore(properties.maxInFlight());
    }

    @Scheduled(fixedDelayString = "${outbox.polling-delay:5s}")
    void dispatch() {
        int reservedSlotCount = reserveAvailableSlots();
        if (reservedSlotCount == 0) {
            return;
        }

        List<OutboxEventJob> jobs;
        long claimStartedAt = System.nanoTime();
        try {
            jobs = outboxEventService.claimProcessableEvents(reservedSlotCount);
        } catch (RuntimeException exception) {
            executionSlots.release(reservedSlotCount);
            log.error(
                    "AI report Outbox batch claim failed",
                    kv("event", "outbox_batch_claim_failed"),
                    exception
            );
            return;
        }

        executionSlots.release(reservedSlotCount - jobs.size());
        if (jobs.isEmpty()) {
            return;
        }

        log.info(
                "AI report Outbox events claimed",
                kv("event", "outbox_batch_claimed"),
                kv("claimed_count", jobs.size()),
                kv("in_flight", inFlightCount()),
                kv("claim_duration_ms", (System.nanoTime() - claimStartedAt) / 1_000_000L)
        );
        jobs.forEach(this::submit);
    }

    private int reserveAvailableSlots() {
        int availableSlotCount = executionSlots.availablePermits();
        if (availableSlotCount == 0 || !executionSlots.tryAcquire(availableSlotCount)) {
            return 0;
        }
        return availableSlotCount;
    }

    private void submit(OutboxEventJob job) {
        try {
            taskExecutor.execute(() -> execute(job));
        } catch (TaskRejectedException exception) {
            releaseRejectedJob(job, exception);
        }
    }

    private void execute(OutboxEventJob job) {
        try {
            processor.process(job);
        } catch (RuntimeException exception) {
            log.error(
                    "AI report Outbox job failed outside processor handling",
                    kv("event", "outbox_job_unhandled_failure"),
                    kv("outbox_event_id", job.eventId()),
                    kv("fencing_token", job.fencingToken()),
                    exception
            );
        } finally {
            executionSlots.release();
        }
    }

    private void releaseRejectedJob(OutboxEventJob job, TaskRejectedException exception) {
        try {
            outboxEventService.releaseClaim(job.eventId(), job.fencingToken());
        } catch (RuntimeException releaseException) {
            exception.addSuppressed(releaseException);
        } finally {
            executionSlots.release();
        }
        log.warn(
                "AI report Outbox job submission rejected",
                kv("event", "outbox_job_rejected"),
                kv("outbox_event_id", job.eventId()),
                kv("fencing_token", job.fencingToken()),
                exception
        );
    }

    private int inFlightCount() {
        return properties.maxInFlight() - executionSlots.availablePermits();
    }
}
