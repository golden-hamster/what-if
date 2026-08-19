package com.goldenhamster.whatif.dto.ai.response;

import com.goldenhamster.whatif.dto.ai.AiReportRequestStatus;

public record AiReportRequestResponse(
        AiReportRequestStatus requestStatus,
        AiReportResponse report
) {

    public static AiReportRequestResponse of(
            AiReportRequestStatus requestStatus,
            AiReportResponse report
    ) {
        return new AiReportRequestResponse(requestStatus, report);
    }

    public static AiReportRequestResponse rejectedBusy(AiReportResponse report) {
        return of(AiReportRequestStatus.REJECTED_BUSY, report);
    }
}
