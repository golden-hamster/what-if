package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiSummaryResponse;

record AiSummaryGenerationPreparation(
        Long aiSummaryId,
        AiSummaryResponse completedResponse
) {

    static AiSummaryGenerationPreparation pending(Long aiSummaryId) {
        return new AiSummaryGenerationPreparation(aiSummaryId, null);
    }

    static AiSummaryGenerationPreparation completed(AiSummaryResponse response) {
        return new AiSummaryGenerationPreparation(null, response);
    }

    boolean isCompleted() {
        return completedResponse != null;
    }
}
