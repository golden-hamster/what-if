package com.goldenhamster.whatif.dto.ai;

import com.goldenhamster.whatif.entity.AiReportStatus;
import com.goldenhamster.whatif.entity.OutboxEventStatus;

public enum AiReportGenerationState {
    QUEUED,
    GENERATING,
    RETRY_WAITING,
    COMPLETED,
    FAILED;

    public static AiReportGenerationState from(
            AiReportStatus reportStatus,
            OutboxEventStatus outboxStatus,
            int retryCount
    ) {
        if (reportStatus == AiReportStatus.COMPLETED) {
            return COMPLETED;
        }
        if (reportStatus == AiReportStatus.FAILED) {
            return FAILED;
        }
        if (outboxStatus == OutboxEventStatus.PROCESSING) {
            return GENERATING;
        }
        if (outboxStatus == OutboxEventStatus.PENDING && retryCount > 0) {
            return RETRY_WAITING;
        }
        return QUEUED;
    }
}
