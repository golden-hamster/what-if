package com.goldenhamster.whatif.event;

import com.goldenhamster.whatif.service.AiReportCapacityGate;

public record AiReportOutboxCreatedEvent(
        Long outboxEventId,
        AiReportCapacityGate.Reservation reservation
) {
}
