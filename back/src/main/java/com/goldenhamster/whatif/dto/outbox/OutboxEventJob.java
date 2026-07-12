package com.goldenhamster.whatif.dto.outbox;

import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventType;
import java.time.LocalDateTime;

public record OutboxEventJob(
        Long eventId,
        OutboxEventType eventType,
        String payload,
        long fencingToken,
        int retryCount,
        LocalDateTime processingStartedAt,
        boolean recoveredFromProcessing
) {

    public static OutboxEventJob of(OutboxEvent outboxEvent, boolean recoveredFromProcessing) {
        return new OutboxEventJob(
                outboxEvent.getId(),
                outboxEvent.getEventType(),
                outboxEvent.getPayload(),
                outboxEvent.getFencingToken(),
                outboxEvent.getRetryCount(),
                outboxEvent.getProcessingStartedAt(),
                recoveredFromProcessing
        );
    }

    public boolean canRestartPendingSummary() {
        return recoveredFromProcessing || retryCount > 0;
    }
}
