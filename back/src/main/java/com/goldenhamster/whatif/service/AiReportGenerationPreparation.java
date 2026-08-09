package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiReportResponse;

record AiReportGenerationPreparation(
        Long aiReportId,
        AiReportResponse completedResponse,
        boolean discarded
) {

    static AiReportGenerationPreparation pending(Long aiReportId) {
        return new AiReportGenerationPreparation(aiReportId, null, false);
    }

    static AiReportGenerationPreparation completed(Long aiReportId, AiReportResponse response) {
        return new AiReportGenerationPreparation(aiReportId, response, false);
    }

    static AiReportGenerationPreparation stale() {
        return new AiReportGenerationPreparation(null, null, true);
    }

    boolean isCompleted() {
        return completedResponse != null;
    }

    boolean isDiscarded() {
        return discarded;
    }
}
