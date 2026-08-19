package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.config.AsyncConfig;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AiReportOutboxExecutionService {

    private final OutboxEventService outboxEventService;
    private final AiReportOutboxProcessor processor;
    private final ThreadPoolTaskExecutor taskExecutor;

    public AiReportOutboxExecutionService(
            OutboxEventService outboxEventService,
            AiReportOutboxProcessor processor,
            @Qualifier(AsyncConfig.AI_REPORT_TASK_EXECUTOR) ThreadPoolTaskExecutor taskExecutor
    ) {
        this.outboxEventService = outboxEventService;
        this.processor = processor;
        this.taskExecutor = taskExecutor;
    }

    public void submitPending(
            Long outboxEventId,
            AiReportCapacityGate.Reservation reservation
    ) {
        try {
            taskExecutor.execute(() -> executePending(outboxEventId, reservation));
        } catch (TaskRejectedException exception) {
            reservation.release();
            log.warn(
                    "AI report Outbox job submission rejected before claim",
                    kv("event", "outbox_job_rejected_before_claim"),
                    kv("outbox_event_id", outboxEventId),
                    exception
            );
        }
    }

    private void executePending(
            Long outboxEventId,
            AiReportCapacityGate.Reservation reservation
    ) {
        try {
            Optional<OutboxEventJob> claimed = outboxEventService.claimPendingEvent(outboxEventId);
            claimed.ifPresent(processor::process);
        } catch (RuntimeException exception) {
            log.error(
                    "AI report Outbox claim failed after submission",
                    kv("event", "outbox_job_claim_failed"),
                    kv("outbox_event_id", outboxEventId),
                    exception
            );
        } finally {
            reservation.release();
        }
    }

    public void submitClaimed(
            OutboxEventJob job,
            AiReportCapacityGate.Reservation reservation
    ) {
        try {
            taskExecutor.execute(() -> execute(job, reservation));
        } catch (TaskRejectedException exception) {
            releaseRejectedJob(job, reservation, exception);
        }
    }

    private void execute(
            OutboxEventJob job,
            AiReportCapacityGate.Reservation reservation
    ) {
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
            reservation.release();
        }
    }

    private void releaseRejectedJob(
            OutboxEventJob job,
            AiReportCapacityGate.Reservation reservation,
            TaskRejectedException exception
    ) {
        try {
            outboxEventService.releaseClaim(job.eventId(), job.fencingToken());
        } catch (RuntimeException releaseException) {
            exception.addSuppressed(releaseException);
        } finally {
            reservation.release();
        }
        log.warn(
                "AI report Outbox job submission rejected",
                kv("event", "outbox_job_rejected"),
                kv("outbox_event_id", job.eventId()),
                kv("fencing_token", job.fencingToken()),
                exception
        );
    }
}
