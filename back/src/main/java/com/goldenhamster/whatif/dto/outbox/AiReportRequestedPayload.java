package com.goldenhamster.whatif.dto.outbox;

public record AiReportRequestedPayload(
        Long userId,
        Long simulationId
) {

    public static AiReportRequestedPayload of(Long userId, Long simulationId) {
        return new AiReportRequestedPayload(userId, simulationId);
    }
}
