package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "outbox", name = "worker-enabled", havingValue = "true", matchIfMissing = true)
public class AiReportOutboxRecoveryScheduler {

    private final AiReportCapacityGate capacityGate;
    private final OutboxEventService outboxEventService;
    private final AiReportOutboxExecutionService executionService;

    @Scheduled(fixedDelayString = "${outbox.recovery-polling-delay:1m}")
    void recover() {
        while (outboxEventService.hasProcessableEvents()) {
            AiReportCapacityGate.Reservation reservation = capacityGate.tryAcquire().orElse(null);
            if (reservation == null) {
                return;
            }

            List<OutboxEventJob> jobs;
            try {
                jobs = outboxEventService.claimProcessableEvents(1);
            } catch (RuntimeException exception) {
                reservation.release();
                log.error(
                        "AI report Outbox recovery claim failed",
                        kv("event", "outbox_recovery_claim_failed"),
                        exception
                );
                return;
            }
            if (jobs.isEmpty()) {
                reservation.release();
                return;
            }
            executionService.submitClaimed(jobs.get(0), reservation);
        }
    }
}
