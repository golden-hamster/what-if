package com.goldenhamster.whatif.dto.outbox;

public record AiSummaryRequestedPayload(
        Long userId,
        Long simulationId
) {

    public static AiSummaryRequestedPayload of(Long userId, Long simulationId) {
        return new AiSummaryRequestedPayload(userId, simulationId);
    }
}
