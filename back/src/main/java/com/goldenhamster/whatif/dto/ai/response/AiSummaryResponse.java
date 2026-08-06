package com.goldenhamster.whatif.dto.ai.response;

import com.goldenhamster.whatif.entity.AiSummary;
import com.goldenhamster.whatif.entity.AiSummaryStatus;
import java.time.LocalDateTime;
import java.util.List;

public record AiSummaryResponse(
        Long simulationId,
        AiSummaryStatus status,
        String summary,
        String failureReason,
        LocalDateTime completedAt,
        LocalDateTime createdAt,
        List<AiSummaryCitationResponse> citations
) {

    public static AiSummaryResponse from(AiSummary aiSummary) {
        return new AiSummaryResponse(
                aiSummary.getSimulation().getId(),
                aiSummary.getStatus(),
                aiSummary.getSummary(),
                aiSummary.getFailureReason(),
                aiSummary.getCompletedAt(),
                aiSummary.getCreatedAt(),
                aiSummary.getCitations().stream()
                        .map(AiSummaryCitationResponse::from)
                        .toList()
        );
    }
}
