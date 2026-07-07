package com.goldenhamster.whatif.dto.outbox;

import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventType;

public record OutboxEventJob(
        Long eventId,
        OutboxEventType eventType,
        String payload,
        boolean recoveredFromProcessing
) {

    public static OutboxEventJob of(OutboxEvent outboxEvent, boolean recoveredFromProcessing) {
        return new OutboxEventJob(
                outboxEvent.getId(),
                outboxEvent.getEventType(),
                outboxEvent.getPayload(),
                recoveredFromProcessing
        );
    }
}
