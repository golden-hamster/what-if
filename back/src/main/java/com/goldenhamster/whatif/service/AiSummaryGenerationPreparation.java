package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiSummaryResponse;

record AiSummaryGenerationPreparation(
        Long aiSummaryId,
        AiSummaryResponse completedResponse,
        boolean discarded
) {

    static AiSummaryGenerationPreparation pending(Long aiSummaryId) {
        return new AiSummaryGenerationPreparation(aiSummaryId, null, false);
    }

    static AiSummaryGenerationPreparation completed(Long aiSummaryId, AiSummaryResponse response) {
        return new AiSummaryGenerationPreparation(aiSummaryId, response, false);
    }

    static AiSummaryGenerationPreparation stale() {
        return new AiSummaryGenerationPreparation(null, null, true);
    }

    boolean isCompleted() {
        return completedResponse != null;
    }

    boolean isDiscarded() {
        return discarded;
    }
}
