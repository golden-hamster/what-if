package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiReportResponse;

public record AiReportGenerationResult(
        AiReportResponse response,
        boolean applied
) {

    public static AiReportGenerationResult applied(AiReportResponse response) {
        return new AiReportGenerationResult(response, true);
    }

    public static AiReportGenerationResult discarded() {
        return new AiReportGenerationResult(null, false);
    }

    public boolean isDiscarded() {
        return !applied;
    }
}
