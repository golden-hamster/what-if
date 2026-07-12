package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiSummaryResponse;

public record AiSummaryGenerationResult(
        AiSummaryResponse response,
        boolean applied
) {

    public static AiSummaryGenerationResult applied(AiSummaryResponse response) {
        return new AiSummaryGenerationResult(response, true);
    }

    public static AiSummaryGenerationResult discarded() {
        return new AiSummaryGenerationResult(null, false);
    }

    public boolean isDiscarded() {
        return !applied;
    }
}
