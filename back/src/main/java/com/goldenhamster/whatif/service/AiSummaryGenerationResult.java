package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ai.response.AiSummaryResponse;
import com.goldenhamster.whatif.entity.AiSummaryStatus;

public record AiSummaryGenerationResult(
        AiSummaryResponse response,
        boolean retryableFailure
) {

    public static AiSummaryGenerationResult completed(AiSummaryResponse response) {
        return new AiSummaryGenerationResult(response, false);
    }

    public static AiSummaryGenerationResult failure(AiSummaryResponse response, boolean retryableFailure) {
        return new AiSummaryGenerationResult(response, retryableFailure);
    }

    public boolean isCompleted() {
        return response.status() == AiSummaryStatus.COMPLETED;
    }

    public boolean isRetryableFailure() {
        return response.status() == AiSummaryStatus.FAILED && retryableFailure;
    }
}
